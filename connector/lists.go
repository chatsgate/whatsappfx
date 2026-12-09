package main

import (
	"context"
	"encoding/json"

	"go.mau.fi/whatsmeow/appstate"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

// WhatsApp's lists and WhatsApp Business's labels are one thing in app state: a "label" with a type, and its chats.
func (s *session) onLists(raw any) bool {
	switch e := raw.(type) {
	case *events.LabelEdit:
		emit("list", map[string]any{"id": e.LabelID, "name": e.Action.GetName(), "type": e.Action.GetType().String(),
			"order": e.Action.GetOrderIndex(), "deleted": e.Action.GetDeleted()})
	case *events.LabelAssociationChat:
		emit("listchat", map[string]any{"id": e.LabelID, "jid": e.JID.String(), "alt": s.altJID(e.JID), "on": e.Action.GetLabeled()})
	case *events.AppState:
		if len(e.Index) == 0 || e.Index[0] != appstate.IndexFavorites {
			return false
		}
		jids := []string{}
		for _, f := range e.GetFavoritesAction().GetFavorites() {
			jid, err := types.ParseJID(f.GetID())
			if err != nil {
				continue
			}
			jids = append(jids, jid.String())
			if alt := s.altJID(jid); alt != "" {
				jids = append(jids, alt)
			}
		}
		emit("favorites", map[string]any{"jids": jids})
	default:
		return false
	}
	return true
}

// Puts a chat on a list (a label) or takes it off.
func (s *session) listSet(r request) error {
	var a struct {
		Chat string `json:"chat"`
		List string `json:"list"`
		On   bool   `json:"on"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	chat, err := types.ParseJID(a.Chat)
	if err != nil {
		return err
	}
	if err := s.cli().SendAppState(context.Background(), appstate.BuildLabelChat(chat, a.List, a.On)); err != nil {
		return err
	}
	ok(r.ID, map[string]any{"on": a.On})
	return nil
}
