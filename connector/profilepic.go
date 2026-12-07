package main

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/types"
)

// Profile pictures and group icons are fetched one at a time, with a gap between requests: a window
// scrolling through hundreds of chats must not turn into a burst WhatsApp reads as scraping.
var (
	picMu   sync.Mutex
	picLast time.Time
)

const (
	picGap     = 400 * time.Millisecond
	picNoneTTL = 24 * time.Hour // how long "no picture" / "hidden from us" is believed before asking again
	picMaxSize = 2 << 20
)

// The avatars live beside the spool, under the account's own folder, so each number has its own.
func (s *session) avatarDir() string {
	return filepath.Join(filepath.Dir(s.spoolDir), "avatars")
}

func picName(jid string) string {
	return strings.NewReplacer(":", "_", "/", "_", "\\", "_", "@", "_").Replace(jid)
}

// profilePicture answers {"jid": "...", "force": false} with {"path": "<file>", "id": "<picture id>"},
// or {"path": "", "none": "notset"|"hidden"} when there is no picture to show. A file is kept as
// <name>.<pictureId>.jpg, so the id of what is on disk is known without asking; the id is passed to
// WhatsApp as ExistingID and an unchanged picture costs one tiny query and no download.
func (s *session) profilePicture(r request) error {
	var a struct {
		Jid   string `json:"jid"`
		Force bool   `json:"force"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	jid, err := types.ParseJID(a.Jid)
	if err != nil {
		return err
	}
	dir := s.avatarDir()
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return err
	}
	base := picName(a.Jid)
	none := filepath.Join(dir, base+".none")
	if !a.Force {
		if st, err := os.Stat(none); err == nil && time.Since(st.ModTime()) < picNoneTTL {
			kind, _ := os.ReadFile(none)
			ok(r.ID, map[string]any{"path": "", "none": string(kind)})
			return nil
		}
	}
	existingID, existingPath := "", ""
	if m, _ := filepath.Glob(filepath.Join(dir, base+".*.jpg")); len(m) > 0 {
		existingPath = m[0]
		existingID = strings.TrimSuffix(strings.TrimPrefix(filepath.Base(existingPath), base+"."), ".jpg")
	}

	// A LID chat is asked about under the phone number when we know it: that is the address WhatsApp answers for.
	ask := jid
	if jid.Server == types.HiddenUserServer {
		if pn := s.pn(jid); pn != "" {
			if parsed, err := types.ParseJID(pn); err == nil {
				ask = parsed
			}
		}
	}

	picMu.Lock()
	if wait := picGap - time.Since(picLast); wait > 0 {
		time.Sleep(wait)
	}
	picLast = time.Now()
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	info, err := s.cli().GetProfilePictureInfo(ctx, ask, &whatsmeow.GetProfilePictureParams{Preview: true, ExistingID: existingID})
	cancel()
	picMu.Unlock()

	switch {
	case errors.Is(err, whatsmeow.ErrProfilePictureNotSet):
		return s.picNone(r.ID, none, existingPath, "notset")
	case errors.Is(err, whatsmeow.ErrProfilePictureUnauthorized):
		return s.picNone(r.ID, none, existingPath, "hidden")
	case err != nil:
		return err // transient: not remembered, the UI asks again later
	}
	os.Remove(none)
	if info == nil { // unchanged
		if existingPath == "" {
			return errors.New("picture unchanged but none cached")
		}
		os.Chtimes(existingPath, time.Now(), time.Now())
		ok(r.ID, map[string]any{"path": existingPath, "id": existingID})
		return nil
	}
	out := filepath.Join(dir, base+"."+picName(info.ID)+".jpg")
	if err := downloadPic(info.URL, out); err != nil {
		return err
	}
	if existingPath != "" && existingPath != out {
		os.Remove(existingPath)
	}
	ok(r.ID, map[string]any{"path": out, "id": info.ID})
	return nil
}

// Removing the picture later must show as removed, so a stale file is dropped when WhatsApp says none.
func (s *session) picNone(id, none, existing, kind string) error {
	if existing != "" {
		os.Remove(existing)
	}
	os.WriteFile(none, []byte(kind), 0o644)
	ok(id, map[string]any{"path": "", "none": kind})
	return nil
}

func downloadPic(url, out string) error {
	c := &http.Client{Timeout: 30 * time.Second}
	resp, err := c.Get(url)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return errors.New("picture download: " + resp.Status)
	}
	tmp := out + ".part"
	f, err := os.Create(tmp)
	if err != nil {
		return err
	}
	_, err = io.Copy(f, io.LimitReader(resp.Body, picMaxSize))
	f.Close()
	if err != nil {
		os.Remove(tmp)
		return err
	}
	return os.Rename(tmp, out)
}
