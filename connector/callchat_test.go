package main

import (
	"testing"

	"go.mau.fi/whatsmeow/types"
)

func TestACallIsFiledUnderTheOtherPerson(t *testing.T) {
	mePn, meLid := types.NewJID("15550100001", types.DefaultUserServer), types.NewJID("900000000000001", types.HiddenUserServer)
	them := types.NewJID("900000000000002", types.HiddenUserServer)
	own := []types.JID{mePn, meLid}
	for _, c := range []struct {
		name          string
		creator, from types.JID
		placed        string
		chat          types.JID
		mine          bool
	}{
		{"they call", them, them, "", them, false},
		{"placed here, they pick up", meLid, them, "15550100002@s.whatsapp.net", types.NewJID("15550100002", types.DefaultUserServer), true},
		{"placed on another device of ours", meLid, them, "", them, true},
		{"the same under our phone number", mePn, them, "", them, true},
		{"nothing known of the other side", meLid, meLid, "", meLid, true},
		{"a number equal to a LID of ours is not us", types.NewJID("900000000000001", types.DefaultUserServer), them, "", types.NewJID("900000000000001", types.DefaultUserServer), false},
	} {
		if chat, mine := callChat(c.creator, c.from, c.placed, own); chat != c.chat || mine != c.mine {
			t.Errorf("%s: %s %v, want %s %v", c.name, chat, mine, c.chat, c.mine)
		}
	}
}
