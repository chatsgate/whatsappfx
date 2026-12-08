package main

import (
	"context"
	"encoding/json"
	"time"

	"go.mau.fi/whatsmeow/types"
)

// What WhatsApp and this account's own store know about one person, for the contact card: asked only
// when a person opens that card. The names come from the store; the about line is one query.
func (s *session) contactInfo(r request) error {
	var a struct {
		Jid string `json:"jid"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	jid, err := types.ParseJID(a.Jid)
	if err != nil {
		return err
	}
	ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	defer cancel()
	if pn := s.pn(jid); pn != "" {
		if parsed, err := types.ParseJID(pn); err == nil {
			jid = parsed
		}
	}
	jid = jid.ToNonAD()
	row := map[string]any{}
	if jid.Server == types.DefaultUserServer {
		row["phone"] = jid.User
	}
	if c, err := s.cli().Store.Contacts.GetContact(ctx, jid); err == nil && c.Found {
		row["fullName"] = c.FullName
		row["pushName"] = c.PushName
		row["businessName"] = c.BusinessName
	}
	if users, err := s.cli().GetUserInfo(ctx, []types.JID{jid}); err != nil {
		row["aboutError"] = err.Error()
	} else {
		for _, u := range users {
			row["about"] = u.Status
			if v := u.VerifiedName; v != nil && v.Details != nil {
				row["verifiedName"] = v.Details.GetVerifiedName()
			}
		}
	}
	ok(r.ID, row)
	return nil
}
