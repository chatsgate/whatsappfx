package main

import (
	"context"
	"errors"
	"os"
	"path/filepath"
	"testing"
	"time"

	"go.mau.fi/whatsmeow/store"
)

func TestOnlyANewerVersionIsTaken(t *testing.T) {
	ours, read := store.GetWAVersion(), latestVersion
	defer func() { store.SetWAVersion(ours); latestVersion = read }()
	newer, older := ours, ours
	newer[2]++
	older[2]--
	for _, c := range []struct {
		name  string
		page  *store.WAVersionContainer
		err   error
		taken bool
	}{
		{"unreadable", nil, errors.New("no network"), false},
		{"the same", &ours, nil, false},
		{"older", &older, nil, false},
		{"newer", &newer, nil, true},
		{"newer, refused too", &newer, nil, false},
	} {
		latestVersion = func(context.Context) (*store.WAVersionContainer, error) { return c.page, c.err }
		if got := takeNewerVersion(); got != c.taken {
			t.Errorf("%s: taken %v, want %v", c.name, got, c.taken)
		}
	}
	if store.GetWAVersion() != newer {
		t.Errorf("version is %s, want %s", store.GetWAVersion(), newer)
	}
	if got := store.BaseClientPayload.GetUserAgent().GetAppVersion().GetTertiary(); got != newer[2] {
		t.Errorf("the connection would still say %d", got)
	}
}

// Goes to WhatsApp with an empty store and links nothing: WHATSAPPFX_LIVE_VERSION=1.
func TestLiveAnOldVersionGetsAQrCodeAfterAll(t *testing.T) {
	if os.Getenv("WHATSAPPFX_LIVE_VERSION") == "" {
		t.Skip("live")
	}
	ours := store.GetWAVersion()
	defer store.SetWAVersion(ours)
	old := store.WAVersionContainer{2, 3000, 1045649367}
	store.SetWAVersion(old)
	dir := t.TempDir()
	s, err := newSession(&config{StorePath: filepath.Join(dir, "s.db"), SpoolDir: dir, DeviceName: "test"})
	if err != nil {
		t.Fatal(err)
	}
	defer s.container.Close()
	defer s.cli().Disconnect()
	if err := s.pairQR("1"); err != nil {
		t.Fatal(err)
	}
	for end := time.Now().Add(40 * time.Second); time.Now().Before(end); time.Sleep(200 * time.Millisecond) {
		if s.qrSeen.Load() {
			if store.GetWAVersion() == old {
				t.Skip("WhatsApp still accepts the old version: nothing shown")
			}
			t.Logf("a code came, as version %s", store.GetWAVersion())
			return
		}
	}
	t.Fatalf("no code, version %s", store.GetWAVersion())
}
