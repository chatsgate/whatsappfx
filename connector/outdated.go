package main

import (
	"context"
	"net/http"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/store"
)

/*
WhatsApp now and then stops accepting the version number built into the library. Until a new release
was made and installed, every copy of the app was then stuck. So when it refuses ours, the number
WhatsApp's own web page carries is read, taken over, and the connection made again.

Only after a refusal, never routinely: it claims a version this code was not tested with. And only a
number above the refused one is taken, which is also what ends it: refused with the newest number,
there is nothing newer to try, and the app says that it has to be updated.
*/
var latestVersion = func(ctx context.Context) (*store.WAVersionContainer, error) {
	return whatsmeow.GetLatestVersion(ctx, http.DefaultClient)
}

func takeNewerVersion() bool {
	ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	defer cancel()
	old := store.GetWAVersion()
	latest, err := latestVersion(ctx)
	if err != nil {
		logf("version %s refused by WhatsApp, and the current one could not be read: %v", old, err)
		return false
	}
	if !old.LessThan(*latest) {
		logf("version %s refused by WhatsApp, and there is no newer one (its page says %s)", old, latest)
		return false
	}
	store.SetWAVersion(*latest)
	logf("version %s refused by WhatsApp: connecting again as %s", old, latest)
	return true
}

func (s *session) onOutdated() {
	s.versionMu.Lock()
	defer s.versionMu.Unlock()
	if !takeNewerVersion() {
		emit("outdated", nil)
		return
	}
	if s.stayOffline.Load() {
		return
	}
	c := s.cli()
	c.Disconnect() // the refused socket may not be closed yet, and connect would take it for a live one
	if c.Store.ID != nil {
		s.connectUntilUp()
		return
	}
	// Unpaired: the window waits for a QR code, and the channel that would have brought it ended with the refusal.
	// A code by phone number has failed by now and is asked for again by the person, with the new number.
	if s.qrWanted.Load() {
		if err := s.startQR(); err != nil {
			logf("pairing again after the version change: %v", err)
			emit("outdated", nil)
		}
	}
}
