package main

import (
	"slices"
	"testing"

	"go.mau.fi/whatsmeow/appstate"
	"go.mau.fi/whatsmeow/types"
)

func TestASavedContactIsWrittenAsWhatsAppsOwnAppsDo(t *testing.T) {
	pn, lid := types.NewJID("15550100001", types.DefaultUserServer), types.NewJID("900000000001", types.HiddenUserServer)
	p := buildContact(pn, lid, "Asha Example")
	m := p.Mutations[0]
	act := m.Value.GetContactAction()
	if p.Type != appstate.WAPatchCriticalUnblockLow || m.Version != 2 || !slices.Equal(m.Index, []string{"contact", "15550100001@s.whatsapp.net"}) {
		t.Errorf("filed as %s %v version %d", p.Type, m.Index, m.Version)
	}
	if act.GetFullName() != "Asha Example" || act.GetFirstName() != "Asha" || !act.GetSaveOnPrimaryAddressbook() || act.GetLidJID() != lid.String() {
		t.Errorf("written as %v", act)
	}
	if one := buildContact(pn, types.EmptyJID, "Asha").Mutations[0].Value.GetContactAction(); one.LidJID != nil || one.GetFirstName() != "Asha" {
		t.Errorf("without a hidden id: %v", one)
	}
}
