package main

import (
	"context"
	"encoding/json"
	"strings"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/types"
)

// A group as WhatsApp describes it now: its members, who is an admin, and whether this number is one.
// Asked only when a person opens the group's info; nothing is stored.
func (s *session) groupInfo(r request) error {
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
	if jid.Server != types.GroupServer {
		return errorf("%s is not a group", a.Jid)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	info, err := s.cli().GetGroupInfo(ctx, jid)
	if err != nil {
		return err
	}
	me := s.cli().Store.ID
	var meLID types.JID
	if s.cli().Store.LID.User != "" {
		meLID = s.cli().Store.LID
	}
	iAmAdmin := false
	members := make([]map[string]any, 0, len(info.Participants))
	for _, p := range info.Participants {
		row := map[string]any{
			"jid": p.JID.String(), "admin": p.IsAdmin || p.IsSuperAdmin, "superAdmin": p.IsSuperAdmin,
		}
		phone := p.PhoneNumber
		if phone.IsEmpty() && p.JID.Server == types.DefaultUserServer {
			phone = p.JID
		}
		if phone.IsEmpty() {
			if pn := s.pn(p.JID); pn != "" {
				phone, _ = types.ParseJID(pn)
			}
		}
		if !phone.IsEmpty() {
			row["phone"] = phone.User
			if c, err := s.cli().Store.Contacts.GetContact(ctx, phone.ToNonAD()); err == nil && c.Found {
				row["name"] = firstNonEmpty(c.FullName, c.BusinessName, c.PushName, c.FirstName)
			}
		}
		mine := (!me.IsEmpty() && (p.JID.User == me.User || p.PhoneNumber.User == me.User)) ||
			(meLID.User != "" && (p.JID.User == meLID.User || p.LID.User == meLID.User))
		if mine {
			row["me"] = true
			if p.IsAdmin || p.IsSuperAdmin {
				iAmAdmin = true
			}
		}
		members = append(members, row)
	}
	ok(r.ID, map[string]any{
		"jid": info.JID.String(), "name": info.Name, "topic": info.Topic,
		"created": info.GroupCreated.Unix(), "isAnnounce": info.IsAnnounce, "isLocked": info.IsLocked,
		"iAmAdmin": iAmAdmin, "members": members,
	})
	return nil
}

// Adds people to a group, or removes them. Only those two: promoting and demoting admins is not asked for.
// WhatsApp decides: a member who is not an admin is refused, and each person answers with its own code
// (403 when the person's privacy settings need an invitation, 409 when already in, 408 when the number
// is not on WhatsApp). People are given as "jids" (from the member list) or as "numbers" (digits, with country code).
func (s *session) groupMembers(r request) error {
	var a struct {
		Jid     string   `json:"jid"`
		Action  string   `json:"action"`
		Jids    []string `json:"jids"`
		Numbers []string `json:"numbers"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	var action whatsmeow.ParticipantChange
	switch a.Action {
	case "add":
		action = whatsmeow.ParticipantChangeAdd
	case "remove":
		action = whatsmeow.ParticipantChangeRemove
	default:
		return errorf("action must be add or remove")
	}
	group, err := types.ParseJID(a.Jid)
	if err != nil {
		return err
	}
	if group.Server != types.GroupServer {
		return errorf("%s is not a group", a.Jid)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	defer cancel()
	var people []types.JID
	for _, raw := range a.Jids {
		j, err := types.ParseJID(raw)
		if err != nil {
			return err
		}
		people = append(people, j.ToNonAD())
	}
	var notOnWhatsApp []string
	if len(a.Numbers) > 0 {
		phones := make([]string, 0, len(a.Numbers))
		for _, n := range a.Numbers {
			n = strings.TrimLeft(strings.TrimSpace(n), "+")
			if n == "" {
				continue
			}
			phones = append(phones, "+"+n)
		}
		found, err := s.cli().IsOnWhatsApp(ctx, phones)
		if err != nil {
			return err
		}
		for _, f := range found {
			if f.IsIn {
				people = append(people, f.JID.ToNonAD())
			} else {
				notOnWhatsApp = append(notOnWhatsApp, f.Query)
			}
		}
	}
	if len(people) == 0 {
		return errorf("nobody to %s: %d number(s) are not on WhatsApp", a.Action, len(notOnWhatsApp))
	}
	done, err := s.cli().UpdateGroupParticipants(ctx, group, people, action)
	if err != nil {
		return err
	}
	out := make([]map[string]any, 0, len(done))
	for _, p := range done {
		row := map[string]any{"jid": p.JID.String(), "error": p.Error}
		if !p.PhoneNumber.IsEmpty() {
			row["phone"] = p.PhoneNumber.User
		}
		out = append(out, row)
	}
	ok(r.ID, map[string]any{"results": out, "notOnWhatsApp": notOnWhatsApp})
	return nil
}

// Makes a group with the people given as "jids" (this number is added by WhatsApp and is its admin).
func (s *session) groupCreate(r request) error {
	var a struct {
		Name string   `json:"name"`
		Jids []string `json:"jids"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	if strings.TrimSpace(a.Name) == "" || len(a.Jids) == 0 {
		return errorf("a group needs a name and at least one other person")
	}
	people := make([]types.JID, 0, len(a.Jids))
	for _, raw := range a.Jids {
		j, err := types.ParseJID(raw)
		if err != nil {
			return err
		}
		people = append(people, j.ToNonAD())
	}
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	defer cancel()
	info, err := s.cli().CreateGroup(ctx, whatsmeow.ReqCreateGroup{Name: a.Name, Participants: people})
	if err != nil {
		return err
	}
	ok(r.ID, map[string]any{"jid": info.JID.String(), "name": info.Name, "members": len(info.Participants)})
	return nil
}

func (s *session) groupLeave(r request) error {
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
	if jid.Server != types.GroupServer {
		return errorf("%s is not a group", a.Jid)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	if err := s.cli().LeaveGroup(ctx, jid); err != nil {
		return err
	}
	ok(r.ID, map[string]any{"left": jid.String()})
	return nil
}
