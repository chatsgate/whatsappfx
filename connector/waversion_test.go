package main

import (
	"errors"
	"io"
	"net/http"
	"strings"
	"testing"

	"go.mau.fi/whatsmeow/store"
)

type fakeTransport func() (*http.Response, error)

func (f fakeTransport) RoundTrip(*http.Request) (*http.Response, error) { return f() }

func serving(body string) *http.Client {
	return &http.Client{Transport: fakeTransport(func() (*http.Response, error) {
		return &http.Response{StatusCode: 200, Body: io.NopCloser(strings.NewReader(body))}, nil
	})}
}

func TestRefreshWAVersion(t *testing.T) {
	builtIn := store.GetWAVersion()
	defer store.SetWAVersion(builtIn)

	refreshWAVersion(&http.Client{Transport: fakeTransport(func() (*http.Response, error) {
		return nil, errors.New("offline")
	})})
	if got := store.GetWAVersion(); got != builtIn {
		t.Fatalf("failed lookup changed the version to %s", got)
	}

	refreshWAVersion(serving(`"client_revision":1,`))
	if got := store.GetWAVersion(); got != builtIn {
		t.Fatalf("older version was accepted: %s", got)
	}

	refreshWAVersion(serving(`"client_revision":4000000000,`))
	if got := store.GetWAVersion()[2]; got != 4000000000 {
		t.Fatalf("newer version not applied, got %d", got)
	}
}
