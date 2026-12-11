package main

import (
	"context"
	"net/http"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/store"
)

const versionLookupTimeout = 10 * time.Second

// WhatsApp refuses clients announcing an old web version ("outdated"), and the number compiled into
// whatsmeow only moves when the connector is rebuilt. So ask for the current one before dialling.
// It only ever moves forward, and any failure leaves the built-in number in place.
func refreshWAVersion(hc *http.Client) {
	ctx, cancel := context.WithTimeout(context.Background(), versionLookupTimeout)
	defer cancel()
	latest, err := whatsmeow.GetLatestVersion(ctx, hc)
	if err != nil {
		logf("version lookup failed, keeping %s: %v", store.GetWAVersion(), err)
		return
	}
	if current := store.GetWAVersion(); current.LessThan(*latest) {
		store.SetWAVersion(*latest)
		logf("WhatsApp web version updated: %s -> %s", current, *latest)
	}
}
