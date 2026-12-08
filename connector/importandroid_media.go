package main

import (
	"os"
	"path/filepath"
	"strings"

	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

// mediaKind from Android's message type, or from the mime type for a type this does not know that
// still carries an attachment.
func mediaKind(typ int64, mime string, hasMedia bool) string {
	switch typ {
	case 1, 42:
		return "image"
	case 2, 82:
		return "audio"
	case 3, 13, 43:
		return "video"
	case 9:
		return "document"
	case 20:
		return "sticker"
	}
	if !hasMedia {
		return ""
	}
	switch {
	case strings.HasPrefix(mime, "image/"):
		return "image"
	case strings.HasPrefix(mime, "video/"):
		return "video"
	case strings.HasPrefix(mime, "audio/"):
		return "audio"
	}
	return "document"
}

var defaultMime = map[string]string{"image": "image/jpeg", "video": "video/mp4", "audio": "audio/ogg; codecs=opus", "sticker": "image/webp", "document": "application/octet-stream"}

func isVoice(r *msgRow) bool {
	return strings.Contains(r.path.String, "Voice Notes") || strings.Contains(r.mime.String, "opus")
}

func size(r *msgRow) uint64 {
	return uint64(max(r.size.Int64, r.length.Int64, 0))
}

func mediaMessage(kind string, r *msgRow, caption string, ctx *waE2E.ContextInfo) *waE2E.Message {
	mime := firstNonEmpty(r.mime.String, defaultMime[kind])
	n, cap := proto.Uint64(size(r)), nonEmpty(caption)
	secs := proto.Uint32(uint32(max(r.secs.Int64, 0)))
	switch kind {
	case "image":
		return &waE2E.Message{ImageMessage: &waE2E.ImageMessage{Caption: cap, Mimetype: proto.String(mime), FileLength: n, ContextInfo: ctx}}
	case "video":
		return &waE2E.Message{VideoMessage: &waE2E.VideoMessage{Caption: cap, Mimetype: proto.String(mime), FileLength: n, Seconds: secs,
			GifPlayback: proto.Bool(r.typ.Int64 == 13), ContextInfo: ctx}}
	case "audio":
		return &waE2E.Message{AudioMessage: &waE2E.AudioMessage{Mimetype: proto.String(mime), FileLength: n, Seconds: secs,
			PTT: proto.Bool(isVoice(r)), ContextInfo: ctx}}
	case "sticker":
		return &waE2E.Message{StickerMessage: &waE2E.StickerMessage{Mimetype: proto.String(mime), FileLength: n,
			IsAnimated: proto.Bool(r.animated.Bool), ContextInfo: ctx}}
	}
	name := firstNonEmpty(r.mediaName.String, baseName(r.path.String))
	return &waE2E.Message{DocumentMessage: &waE2E.DocumentMessage{FileName: nonEmpty(name), Title: nonEmpty(name), Caption: cap,
		Mimetype: proto.String(mime), FileLength: n, PageCount: proto.Uint32(uint32(max(r.pages.Int64, 0))), ContextInfo: ctx}}
}

// mediaBlock: the flat summary the app files an attachment by, with the file in the backup when it is
// there ("importFrom"). One that is not is "expired": nothing can fetch it any more.
func (im *importer) mediaBlock(r *msgRow, kind string) map[string]any {
	m := map[string]any{"kind": kind, "mimetype": firstNonEmpty(r.mime.String, defaultMime[kind]), "size": size(r)}
	if kind == "audio" && isVoice(r) {
		m["voice"] = true
	}
	if r.secs.Int64 > 0 {
		m["seconds"] = r.secs.Int64
	}
	putIf(m, "filename", firstNonEmpty(r.mediaName.String, baseName(r.path.String)))
	if f := im.media.find(r.path.String); f != "" {
		m["importFrom"], m["expired"] = f, false
		im.counts["mediaInBackup"]++
	} else {
		m["expired"] = true
		im.counts["mediaNotInBackup"]++
	}
	return m
}

type mediaFinder struct {
	base string
	dirs map[string][]string
}

func newMediaFinder(base string) *mediaFinder {
	return &mediaFinder{base: base, dirs: map[string][]string{}}
}

// find: the file a row's file_path names, under the folder that holds Media, or "". Google Drive adds
// an extension to a file that has none (a document without one comes back as .pdf), so a file of the
// same name plus an extension counts too.
func (f *mediaFinder) find(p string) string {
	if f.base == "" || p == "" {
		return ""
	}
	p = strings.ReplaceAll(p, "\\", "/")
	i := strings.Index(p, "Media/")
	if i < 0 {
		return ""
	}
	full := filepath.Join(f.base, filepath.FromSlash(p[i:]))
	if fileExists(full) {
		return full
	}
	dir, name := filepath.Split(full)
	for _, n := range f.list(dir) {
		if strings.HasPrefix(n, name+".") {
			return filepath.Join(dir, n)
		}
	}
	return ""
}

func (f *mediaFinder) list(dir string) []string {
	if names, ok := f.dirs[dir]; ok {
		return names
	}
	var names []string
	if entries, err := os.ReadDir(dir); err == nil {
		for _, e := range entries {
			if !e.IsDir() {
				names = append(names, e.Name())
			}
		}
	}
	f.dirs[dir] = names
	return names
}
