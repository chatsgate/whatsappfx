package main

import (
	"context"
	"encoding/json"
	"strings"
	"time"

	"go.mau.fi/whatsmeow/appstate"
	"go.mau.fi/whatsmeow/proto/waSyncAction"
	"go.mau.fi/whatsmeow/types"
	"google.golang.org/protobuf/proto"
)

// The entry WhatsApp's own apps write when a contact is saved or renamed on a computer. The phone takes it over, into its address
// book too. It is filed under the phone number, also for a person whose chat goes by the hidden id.
func buildContact(pn, lid types.JID, full string) appstate.PatchInfo {
	first, _, _ := strings.Cut(full, " ")
	act := &waSyncAction.ContactAction{
		FullName:                 proto.String(full),
		FirstName:                proto.String(first),
		SaveOnPrimaryAddressbook: proto.Bool(true),
	}
	if !lid.IsEmpty() {
		act.LidJID = proto.String(lid.String())
	}
	return appstate.PatchInfo{
		Type: appstate.WAPatchCriticalUnblockLow,
		Mutations: []appstate.MutationInfo{{
			Index:   []string{appstate.IndexContact, pn.String()},
			Version: 2,
			Value:   &waSyncAction.SyncActionValue{ContactAction: act},
		}},
	}
}

// Saves a person under a name, or gives them another one, on the phone and so on every linked device.
func (s *session) contactSave(r request) error {
	var a struct {
		Jid  string `json:"jid"`
		Name string `json:"name"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	full := strings.Join(strings.Fields(a.Name), " ")
	if full == "" {
		return errorf("a contact needs a name")
	}
	jid, err := types.ParseJID(a.Jid)
	if err != nil {
		return err
	}
	jid = jid.ToNonAD()
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	defer cancel()
	pn, lid := jid, types.EmptyJID
	switch jid.Server {
	case types.DefaultUserServer:
		if l, err := s.cli().Store.LIDs.GetLIDForPN(ctx, jid); err == nil {
			lid = l.ToNonAD()
		}
	case types.HiddenUserServer:
		lid = jid
		pn, err = types.ParseJID(s.pn(jid))
		if err != nil || pn.Server != types.DefaultUserServer {
			return errorf("this person's phone number is not known, and WhatsApp saves contacts by number")
		}
		pn = pn.ToNonAD()
	default:
		return errorf("%s is not a person", a.Jid)
	}
	if err := s.cli().SendAppState(ctx, buildContact(pn, lid, full)); err != nil {
		return err
	}
	first, _, _ := strings.Cut(full, " ")
	ok(r.ID, map[string]any{"jid": pn.String(), "fullName": full, "firstName": first})
	return nil
}
