package main

import (
	"context"
	"encoding/json"
	"os"
	"path/filepath"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/types"
	"google.golang.org/protobuf/encoding/protojson"
	"google.golang.org/protobuf/proto"
)

type forwardArgs struct {
	Chat   string          `json:"chat"`
	Body   json.RawMessage `json:"body"`
	FromMe bool            `json:"fromMe"`
	// Path, when given, is a copy of the attachment on this machine: it is uploaded afresh and the original's keys are not
	// reused (the Java side asks for this when WhatsApp may no longer hold the original file).
	Path string `json:"path"`
	// Local names a copy of the attachment on this machine that is NOT uploaded: it is reported as sentFrom so the forwarded
	// message is filed from it, as a sent file is.
	Local string `json:"local"`
}

// forward sends a message that was received or sent earlier on to another chat, the way WhatsApp forwards: the same content,
// marked as forwarded, an attachment by the original's keys (nothing is uploaded) unless a file to upload is given.
func (s *session) forward(r request) error {
	var a forwardArgs
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	chat, err := types.ParseJID(a.Chat)
	if err != nil {
		return err
	}
	var orig waE2E.Message
	if err := protojson.Unmarshal(a.Body, &orig); err != nil {
		return errorf("the message body is not readable: %v", err)
	}
	msg, kind, err := forwardContent(&orig, a.FromMe)
	if err != nil {
		return err
	}
	sentFrom := a.Local
	if a.Path != "" {
		if err := s.reuploadInto(msg, kind, a.Path); err != nil {
			return err
		}
		sentFrom = a.Path
	}
	resp, err := s.cli().SendMessage(context.Background(), chat, msg)
	if err != nil {
		return err
	}
	msgType := "text"
	if d, _ := pickDownloadable(msg); d != nil {
		msgType = "media"
	}
	s.emitSentAs(chat, resp.ID, resp.Timestamp, msg, msgType, sentFrom)
	ok(r.ID, map[string]any{"id": resp.ID, "ts": resp.Timestamp.Unix(), "kind": kind, "uploaded": a.Path != ""})
	return nil
}

// forwardContent is the message to send for a forward of orig, as WhatsApp builds one: a copy of the content alone (a quote,
// mentions and any other context are dropped), plain text as extended text, and the forwarding score raised by one when the
// message was someone else's. A score above zero marks it "Forwarded"; from five on WhatsApp shows "Forwarded many times". A
// message of our own that was never forwarded goes out unmarked, as WhatsApp sends it. Kinds that WhatsApp does not forward
// (view once, live location, polls, protocol messages) are refused with the reason.
func forwardContent(orig *waE2E.Message, fromMe bool) (*waE2E.Message, string, error) {
	m := orig
	if m.GetEphemeralMessage().GetMessage() != nil {
		m = m.GetEphemeralMessage().GetMessage()
	}
	if m.GetViewOnceMessage() != nil || m.GetViewOnceMessageV2() != nil || m.GetViewOnceMessageV2Extension() != nil ||
		m.GetImageMessage().GetViewOnce() || m.GetVideoMessage().GetViewOnce() || m.GetAudioMessage().GetViewOnce() {
		return nil, "", errorf("a view-once message cannot be forwarded")
	}
	c := proto.Clone(m).(*waE2E.Message)
	out := &waE2E.Message{}
	var ctx **waE2E.ContextInfo
	kind := ""
	switch {
	case c.Conversation != nil:
		out.ExtendedTextMessage = &waE2E.ExtendedTextMessage{Text: c.Conversation}
		ctx, kind = &out.ExtendedTextMessage.ContextInfo, "text"
	case c.ExtendedTextMessage != nil:
		out.ExtendedTextMessage = c.ExtendedTextMessage
		ctx, kind = &out.ExtendedTextMessage.ContextInfo, "text"
	case c.ImageMessage != nil:
		out.ImageMessage = c.ImageMessage
		ctx, kind = &out.ImageMessage.ContextInfo, "image"
	case c.VideoMessage != nil:
		out.VideoMessage = c.VideoMessage
		ctx, kind = &out.VideoMessage.ContextInfo, "video"
	case c.AudioMessage != nil:
		out.AudioMessage = c.AudioMessage
		ctx, kind = &out.AudioMessage.ContextInfo, "audio"
	case c.DocumentMessage != nil:
		out.DocumentMessage = c.DocumentMessage
		ctx, kind = &out.DocumentMessage.ContextInfo, "document"
	case c.GetDocumentWithCaptionMessage().GetMessage().GetDocumentMessage() != nil:
		out.DocumentMessage = c.GetDocumentWithCaptionMessage().GetMessage().GetDocumentMessage()
		ctx, kind = &out.DocumentMessage.ContextInfo, "document"
	case c.StickerMessage != nil:
		out.StickerMessage = c.StickerMessage
		ctx, kind = &out.StickerMessage.ContextInfo, "sticker"
	case c.ContactMessage != nil:
		out.ContactMessage = c.ContactMessage
		ctx, kind = &out.ContactMessage.ContextInfo, "contact"
	case c.ContactsArrayMessage != nil:
		out.ContactsArrayMessage = c.ContactsArrayMessage
		ctx, kind = &out.ContactsArrayMessage.ContextInfo, "contact"
	case c.LocationMessage != nil:
		out.LocationMessage = c.LocationMessage
		ctx, kind = &out.LocationMessage.ContextInfo, "location"
	case c.LiveLocationMessage != nil:
		return nil, "", errorf("a live location cannot be forwarded")
	default:
		return nil, "", errorf("this kind of message cannot be forwarded")
	}
	score := (*ctx).GetForwardingScore()
	if !fromMe {
		score++
	}
	*ctx = nil
	if score > 0 {
		*ctx = &waE2E.ContextInfo{IsForwarded: proto.Bool(true), ForwardingScore: proto.Uint32(score)}
	}
	return out, kind, nil
}

// reuploadInto uploads the file at path and puts its keys into the attachment of msg in place of the original's; the rest of
// the attachment (caption, file name, thumbnail, size on screen, length of a voice note) is the original's.
func (s *session) reuploadInto(msg *waE2E.Message, kind, path string) error {
	info, err := os.Stat(path)
	if err != nil {
		return err
	}
	if kind != "document" && info.Size() > maxInlineMediaBytes {
		return errorf("%s is %.1f MB, over WhatsApp's 16 MB limit for %s", filepath.Base(path), float64(info.Size())/(1024*1024), kind)
	}
	f, err := os.Open(path)
	if err != nil {
		return err
	}
	defer f.Close()
	up, err := s.cli().UploadReader(context.Background(), f, nil, mediaTypeFor(kind))
	if err != nil {
		return err
	}
	return applyUpload(msg, up)
}

// applyUpload puts the keys of a fresh upload into the attachment. What was derived from the original's encrypted file (the
// sidecars a client streams or previews by, the separately uploaded thumbnail and mid-quality copies) would not match the new
// file, so it is dropped; the small thumbnail inside the message stays.
func applyUpload(msg *waE2E.Message, up whatsmeow.UploadResponse) error {
	url, path, length, at := proto.String(up.URL), proto.String(up.DirectPath), proto.Uint64(up.FileLength), proto.Int64(time.Now().Unix())
	switch {
	case msg.ImageMessage != nil:
		v := msg.ImageMessage
		v.URL, v.DirectPath, v.MediaKey, v.FileEncSHA256, v.FileSHA256, v.FileLength, v.MediaKeyTimestamp = url, path, up.MediaKey, up.FileEncSHA256, up.FileSHA256, length, at
		v.FirstScanSidecar, v.FirstScanLength, v.ScansSidecar, v.ScanLengths = nil, nil, nil, nil
		v.MidQualityFileSHA256, v.MidQualityFileEncSHA256, v.StaticURL = nil, nil, nil
		v.ThumbnailDirectPath, v.ThumbnailSHA256, v.ThumbnailEncSHA256 = nil, nil, nil
	case msg.VideoMessage != nil:
		v := msg.VideoMessage
		v.URL, v.DirectPath, v.MediaKey, v.FileEncSHA256, v.FileSHA256, v.FileLength, v.MediaKeyTimestamp = url, path, up.MediaKey, up.FileEncSHA256, up.FileSHA256, length, at
		v.StreamingSidecar, v.StaticURL = nil, nil
		v.ThumbnailDirectPath, v.ThumbnailSHA256, v.ThumbnailEncSHA256 = nil, nil, nil
	case msg.AudioMessage != nil:
		v := msg.AudioMessage
		v.URL, v.DirectPath, v.MediaKey, v.FileEncSHA256, v.FileSHA256, v.FileLength, v.MediaKeyTimestamp = url, path, up.MediaKey, up.FileEncSHA256, up.FileSHA256, length, at
		v.StreamingSidecar = nil
	case msg.DocumentMessage != nil:
		v := msg.DocumentMessage
		v.URL, v.DirectPath, v.MediaKey, v.FileEncSHA256, v.FileSHA256, v.FileLength, v.MediaKeyTimestamp = url, path, up.MediaKey, up.FileEncSHA256, up.FileSHA256, length, at
		v.ThumbnailDirectPath, v.ThumbnailSHA256, v.ThumbnailEncSHA256 = nil, nil, nil
	case msg.StickerMessage != nil:
		v := msg.StickerMessage
		v.URL, v.DirectPath, v.MediaKey, v.FileEncSHA256, v.FileSHA256, v.FileLength, v.MediaKeyTimestamp = url, path, up.MediaKey, up.FileEncSHA256, up.FileSHA256, length, at
		v.FirstFrameSidecar = nil
	default:
		return errorf("this message has no attachment to upload")
	}
	return nil
}
