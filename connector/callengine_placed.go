package main

import (
	"time"

	"go.mau.fi/whatsmeow/types"
)

// Calls placed here, in the chat of the person called. WhatsApp sends this device nothing about its own offer or its own hang-up, so
// both are recorded from here; what the other side does (accept, reject, terminate) comes as events and is filed under the same chat.

// The chat a call was placed to from here, or "". Kept for as long as the client lives: the last stanzas of a call come after its end.
func (e *callEngine) placedTo(callID string) string {
	if v, found := e.placed.Load(callID); found {
		return v.(string)
	}
	return ""
}

func (e *callEngine) placedRow(lc *liveCall, state, detail string) {
	if lc.call == nil {
		return
	}
	id := lc.call.ID()
	own := ownJIDs(e.cli)
	if len(own) == 0 {
		return
	}
	media := ""
	if state == "offer" {
		media = "audio"
	}
	call := map[string]any{"callId": id, "state": state, "from": own[0].String()}
	if media != "" {
		call["media"] = media
	}
	if detail != "" {
		call["detail"] = detail
	}
	p := map[string]any{
		"source": "live", "chat": lc.chat, "sender": own[0].String(), "fromMe": true, "isGroup": false,
		"id": "call-" + id + "-" + state, "ts": time.Now().Unix(), "type": "call", "text": callText(state, media, detail), "call": call,
	}
	if to, err := types.ParseJID(lc.chat); err == nil {
		if pn := pnOf(e.cli, to); pn != "" {
			p["chatPn"] = pn
		}
	}
	emit("call", p)
}
