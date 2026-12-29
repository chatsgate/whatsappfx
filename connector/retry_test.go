package main

import (
	"testing"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waMmsRetry"
	"go.mau.fi/whatsmeow/store"
	"google.golang.org/protobuf/proto"
)

func TestAFileThePhoneGaveAgainIsNotRefused(t *testing.T) {
	answer := func(result waMmsRetry.MediaRetryNotification_ResultType, path string) *waMmsRetry.MediaRetryNotification {
		return &waMmsRetry.MediaRetryNotification{Result: &result, DirectPath: proto.String(path)}
	}
	if retryRefused(answer(waMmsRetry.MediaRetryNotification_SUCCESS, "/v/file")) {
		t.Error("success with a path is refused")
	}
	for _, n := range []*waMmsRetry.MediaRetryNotification{
		answer(waMmsRetry.MediaRetryNotification_GENERAL_ERROR, "/v/file"),
		answer(waMmsRetry.MediaRetryNotification_NOT_FOUND, ""),
		answer(waMmsRetry.MediaRetryNotification_SUCCESS, ""),
	} {
		if !retryRefused(n) {
			t.Errorf("%v with path %q is not refused", n.GetResult(), n.GetDirectPath())
		}
	}
}

func TestConnectTakesBackADisconnect(t *testing.T) {
	s := &session{}
	// a removed device: connect stops before it dials anything
	s.ref.Store(whatsmeow.NewClient(&store.Device{Deleted: true}, nil))
	s.stayOffline.Store(true)
	if err := s.userConnect(); err == nil {
		t.Fatal("a removed device connected")
	}
	if s.stayOffline.Load() {
		t.Error("still to stay offline after connect")
	}
}
