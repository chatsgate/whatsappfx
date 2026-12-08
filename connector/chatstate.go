package main

import (
	"context"
	"encoding/json"
	"time"

	"go.mau.fi/whatsmeow/appstate"
	"go.mau.fi/whatsmeow/proto/waCommon"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

// What the phone and the other linked devices say about a chat as a whole: pinned, archived, marked unread or read (app state),
// and "I have read it there" (a receipt from one of our own devices).
func (s *session) onChatState(raw any) bool {
	switch e := raw.(type) {
	case *events.Pin:
		at := int64(0)
		if e.Action.GetPinned() {
			at = e.Timestamp.Unix()
		}
		s.emitChatState(e.JID, map[string]any{"pinned": at})
	case *events.Archive:
		s.emitChatState(e.JID, map[string]any{"archived": e.Action.GetArchived()})
	case *events.Receipt:
		if readElsewhere(e) {
			s.emitChatState(e.Chat, map[string]any{"read": true, "ts": e.Timestamp.Unix()})
		}
	case *events.MarkChatAsRead:
		// the newest message the action covers: a later one is still unread
		ts := e.Action.GetMessageRange().GetLastMessageTimestamp()
		if ts == 0 {
			ts = e.Timestamp.Unix()
		}
		s.emitChatState(e.JID, map[string]any{"read": e.Action.GetRead(), "ts": ts})
	default:
		return false
	}
	return true
}

func readElsewhere(e *events.Receipt) bool {
	return e.Type == types.ReceiptTypeReadSelf || (e.Type == types.ReceiptTypeRead && e.IsFromMe)
}

// The collections that hold chat state. Contacts (critical_unblock_low) are left alone.
var chatCollections = []appstate.WAPatchName{appstate.WAPatchRegularLow, appstate.WAPatchRegularHigh, appstate.WAPatchRegular}

// whatsmeow reports nothing from a first (full) sync, so a device linked before this version never heard what was already pinned,
// archived or marked. Reading the collections again, with events, tells it once.
func (s *session) resync(r request) error {
	c := s.cli()
	c.EmitAppStateEventsOnFullSync = true
	defer func() { c.EmitAppStateEventsOnFullSync = false }()
	for _, name := range chatCollections {
		if err := c.FetchAppState(context.Background(), name, true, false); err != nil {
			return errorf("%s: %w", name, err)
		}
	}
	ok(r.ID, map[string]any{"resynced": len(chatCollections)})
	return nil
}

// A chat can be named by its phone number or by its LID, and which one the index holds depends on how its messages came:
// both are sent, and the daemon writes to the one it has.
func (s *session) emitChatState(jid types.JID, data map[string]any) {
	data["jid"] = jid.String()
	if alt := s.altJID(jid); alt != "" {
		data["alt"] = alt
	}
	emit("chatstate", data)
}

func (s *session) altJID(jid types.JID) string {
	if jid.Server == types.HiddenUserServer {
		return s.pn(jid)
	}
	if jid.Server != types.DefaultUserServer {
		return ""
	}
	lid, err := s.cli().Store.LIDs.GetLIDForPN(context.Background(), jid)
	if err != nil || lid.IsEmpty() {
		return ""
	}
	return lid.String()
}

func (s *session) pinChat(r request) error {
	var a struct {
		Chat   string `json:"chat"`
		Pinned bool   `json:"pinned"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	chat, err := types.ParseJID(a.Chat)
	if err != nil {
		return err
	}
	if err := s.cli().SendAppState(context.Background(), appstate.BuildPin(chat, a.Pinned)); err != nil {
		return err
	}
	ok(r.ID, map[string]any{"pinned": a.Pinned})
	return nil
}

// Marks the chat read or unread on the account's own devices. No read receipt goes to anyone.
func (s *session) markChat(r request) error {
	var a struct {
		msgRef
		Read bool `json:"read"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	chat, sender, err := a.jids()
	if err != nil {
		return err
	}
	var last time.Time
	var key *waCommon.MessageKey
	if a.ID != "" {
		last = time.Unix(a.Ts, 0)
		id, remote, fromMe := a.ID, chat.String(), a.FromMe
		key = &waCommon.MessageKey{RemoteJID: &remote, ID: &id, FromMe: &fromMe}
		if chat.Server == types.GroupServer && !fromMe {
			p := sender.ToNonAD().String()
			key.Participant = &p
		}
	}
	if err := s.cli().SendAppState(context.Background(), appstate.BuildMarkChatAsRead(chat, a.Read, last, key)); err != nil {
		return err
	}
	ok(r.ID, map[string]any{"read": a.Read})
	return nil
}
