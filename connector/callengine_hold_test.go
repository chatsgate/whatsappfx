package main

import (
	"bufio"
	"bytes"
	"context"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/purpshell/meowcaller"
	"go.mau.fi/whatsmeow"
	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/store"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
	waLog "go.mau.fi/whatsmeow/util/log"
)

// PRP 001C. The stanza sequences below are the ones of 2026-12-07 (identifiers replaced): our number is
// user 111 (this PC is device 36, WhatsApp Desktop device 35, the phone device 0), the caller is user 222.

func lidOf(user string, device uint16) types.JID {
	return types.JID{User: user, Device: device, Server: types.HiddenUserServer}
}

var (
	ourPhone, ourDesktop, thisPC = lidOf("111", 0), lidOf("111", 35), lidOf("111", 36)
	callerDevice, callerUser     = lidOf("222", 2), lidOf("222", 0)
)

// An offline client of our number with the call engine on it, and in place of meowcaller's own event
// handlers a recorder of what reaches them. Also captures what the connector tells the daemon.
type holdRig struct {
	t      *testing.T
	c      *whatsmeow.Client
	e      *callEngine
	mu     sync.Mutex
	seen   []string // events that reached "meowcaller", as "<type>:<call id>"
	out    *bytes.Buffer
	onSeen func(evt any)
}

func newHoldRig(t *testing.T) *holdRig {
	t.Helper()
	pn := types.JID{User: "15550000001", Device: 36, Server: types.DefaultUserServer}
	c := whatsmeow.NewClient(&store.Device{ID: &pn, LID: thisPC}, waLog.Noop)
	e := newCallEngine(c)
	if e.broken != "" {
		t.Fatal(e.broken)
	}
	if len(e.inner) == 0 {
		t.Fatal("no meowcaller event handler was screened")
	}
	r := &holdRig{t: t, c: c, e: e, out: &bytes.Buffer{}}
	for i := range e.inner {
		e.inner[i] = func(evt any) bool {
			r.mu.Lock()
			switch ev := evt.(type) {
			case *events.CallOffer:
				r.seen = append(r.seen, "offer:"+ev.CallID)
			case *events.CallRelayLatency:
				r.seen = append(r.seen, "relaylatency:"+ev.CallID)
			case *events.CallReject:
				r.seen = append(r.seen, "reject:"+ev.CallID)
			case *events.CallTerminate:
				r.seen = append(r.seen, "terminate:"+ev.CallID)
			case *events.CallAccept:
				r.seen = append(r.seen, "accept:"+ev.CallID)
			}
			fn := r.onSeen
			r.mu.Unlock()
			if fn != nil {
				fn(evt)
			}
			return true
		}
	}
	outMu.Lock()
	outBuf = bufio.NewWriter(r.out)
	outMu.Unlock()
	t.Cleanup(func() {
		outMu.Lock()
		outBuf = bufio.NewWriter(&bytes.Buffer{})
		outMu.Unlock()
	})
	return r
}

func (r *holdRig) deliver(tag, id string, from, creator types.JID, attrs waBinary.Attrs, kids ...waBinary.Node) {
	r.t.Helper()
	a := waBinary.Attrs{"call-id": id, "call-creator": creator}
	for k, v := range attrs {
		a[k] = v
	}
	n := &waBinary.Node{Tag: "call", Attrs: waBinary.Attrs{"id": "S" + tag + id, "from": from, "t": "1796594884", "platform": "web"},
		Content: []waBinary.Node{{Tag: tag, Attrs: a, Content: kids}}}
	callNodeHandler(r.t, r.c)(context.Background(), n)
}

func (r *holdRig) meowcallerSaw() []string {
	r.mu.Lock()
	defer r.mu.Unlock()
	return append([]string(nil), r.seen...)
}

func (r *holdRig) told() string {
	outMu.Lock()
	defer outMu.Unlock()
	return r.out.String()
}

// 7 Dec: a caller on WhatsApp Web rings our number; WhatsApp Desktop (device 35) turns it down within
// 3 s without ringing (a later test showed such a reject is reason="busy"); the phone rings on. Before: meowcaller
// had preaccepted at once and ended our side on Desktop's reject, so this PC could not answer. Now meowcaller
// hears nothing, so nothing is sent, and the call rings on here until the caller's word.
func TestARingingCallSendsNothingAndOutlivesADesktopReject(t *testing.T) {
	r := newHoldRig(t)
	r.deliver("offer", "C1", callerDevice, callerUser, nil, waBinary.Node{Tag: "audio", Attrs: waBinary.Attrs{"rate": "16000"}})
	r.deliver("relaylatency", "C1", callerDevice, callerUser, nil)
	r.deliver("reject", "C1", ourDesktop, callerUser, waBinary.Attrs{"count": "0", "reason": "busy"})
	r.deliver("terminate", "C1", ourPhone, callerUser, waBinary.Attrs{"reason": "timeout"})

	if saw := r.meowcallerSaw(); len(saw) != 0 {
		t.Fatalf("meowcaller heard of a call that only rang here (it would have preaccepted it): %v", saw)
	}
	if !r.e.isPending("C1") {
		t.Fatal("a linked device's reject, or the phone's own timeout, ended the call here")
	}
	told := r.told()
	if !strings.Contains(told, `"state":"ringing"`) || !strings.Contains(told, `"callId":"C1"`) {
		t.Fatalf("the daemon was not told the call rings: %s", told)
	}
	if strings.Contains(told, `"state":"ended"`) {
		t.Fatalf("the daemon was told the call ended: %s", told)
	}

	r.deliver("terminate", "C1", callerDevice, callerUser, waBinary.Attrs{"reason": "accepted_elsewhere"})
	if r.e.isPending("C1") {
		t.Fatal("the caller's terminate did not end it")
	}
	if !strings.Contains(r.told(), `"reason":"accepted_elsewhere"`) {
		t.Fatalf("the end was not told with its reason: %s", r.told())
	}
	if saw := r.meowcallerSaw(); len(saw) != 0 {
		t.Fatalf("meowcaller heard of a call never answered here: %v", saw)
	}
}

// The person declines on the phone (device 0): this PC stops ringing too. Picked up on the phone: the same.
func TestThePhonesDeclineOrPickUpEndsTheRingingHere(t *testing.T) {
	r := newHoldRig(t)
	r.deliver("offer", "D1", callerDevice, callerUser, nil)
	r.deliver("reject", "D1", ourPhone, callerUser, nil)
	if r.e.isPending("D1") {
		t.Fatal("the phone's decline did not end the ringing here")
	}
	r.deliver("offer", "D2", callerDevice, callerUser, nil)
	r.deliver("accept", "D2", ourPhone, callerUser, nil)
	if r.e.isPending("D2") {
		t.Fatal("picked up on the phone, still ringing here")
	}
	r.deliver("offer", "D3", callerDevice, callerUser, waBinary.Attrs{"is_call_ended": "1", "terminate_reason": "accepted_elsewhere"})
	if r.e.isPending("D3") {
		t.Fatal("an offer that says the call ended rang here")
	}
	if saw := r.meowcallerSaw(); len(saw) != 0 {
		t.Fatalf("meowcaller heard of calls never answered here: %v", saw)
	}
}

// Matrix row (d) of 7 Dec: Decline pressed on WhatsApp Desktop sends <reject count="0"> with no reason, and
// the phone stopped ringing within a second. This PC stops too, and says so; nothing is sent from here.
func TestADeclineOnDesktopEndsTheRingingHere(t *testing.T) {
	r := newHoldRig(t)
	r.deliver("offer", "D4", callerDevice, callerUser, nil)
	r.deliver("reject", "D4", ourDesktop, callerUser, waBinary.Attrs{"count": "0"})
	if r.e.isPending("D4") {
		t.Fatal("rang on after the person declined on Desktop")
	}
	if !strings.Contains(r.told(), `"reason":"declined on another device"`) {
		t.Fatalf("the end was not told: %s", r.told())
	}
	if saw := r.meowcallerSaw(); len(saw) != 0 {
		t.Fatalf("meowcaller heard of a call never answered here: %v", saw)
	}
}

// Answer pressed here: meowcaller gets the offer first, then the relay stanzas in the order they came, and
// the caller's mute_v2 (held unacked) is handed to the answered call, so meowcaller's accept follows.
func TestAnswerHandsTheHeldCallToMeowcallerInOrder(t *testing.T) {
	r := newHoldRig(t)
	lc := &liveCall{call: &meowcaller.Call{}}
	r.onSeen = func(evt any) {
		if ev, ok := evt.(*events.CallOffer); ok { // what meowcaller's OnIncomingCall does through track()
			r.e.mu.Lock()
			r.e.calls[ev.CallID] = lc
			r.e.mu.Unlock()
		}
	}
	var acked atomic.Int32
	r.deliver("offer", "A1", callerDevice, callerUser, nil)
	r.deliver("relaylatency", "A1", callerDevice, callerUser, nil)
	r.deliver("transport", "A1", callerDevice, callerUser, nil)
	mute := &waBinary.Node{Tag: "call", Attrs: waBinary.Attrs{"id": "M1", "from": callerDevice},
		Content: []waBinary.Node{{Tag: "mute_v2", Attrs: waBinary.Attrs{"call-id": "A1", "mute-state": "0"}}}}
	if r.e.onCallNode(mute, func(*waBinary.Node) { acked.Add(1) }) != nil {
		t.Fatal("the mute_v2 of a held call went on at once")
	}
	if saw := r.meowcallerSaw(); len(saw) != 0 {
		t.Fatalf("meowcaller heard of it before the answer: %v", saw)
	}

	got, err := r.e.unhold("A1")
	if err != nil || got != lc {
		t.Fatalf("unhold: %v %v", got, err)
	}
	saw := r.meowcallerSaw()
	if strings.Join(saw, " ") != "offer:A1 relaylatency:A1" {
		t.Fatalf("meowcaller was handed %v (transport events are held too but not recorded here)", saw)
	}
	if r.e.isPending("A1") {
		t.Fatal("still held after the answer")
	}
	r.e.answered(lc)
	waitCount(t, &acked, 1)
	if !lc.muteSeen {
		t.Fatal("the caller's mute_v2 was not handed to meowcaller's accept")
	}
}

// A call that no one picks up here and no word ends stops ringing after pendingRingLimit, sending nothing;
// its held stanzas are acked.
func TestAHeldCallRingsOut(t *testing.T) {
	limit := pendingRingLimit
	pendingRingLimit = 100 * time.Millisecond
	defer func() { pendingRingLimit = limit }()
	r := newHoldRig(t)
	var acked atomic.Int32
	r.deliver("offer", "R1", callerDevice, callerUser, nil)
	mute := &waBinary.Node{Tag: "call", Attrs: waBinary.Attrs{"id": "M2", "from": callerDevice},
		Content: []waBinary.Node{{Tag: "mute_v2", Attrs: waBinary.Attrs{"call-id": "R1", "mute-state": "1"}}}}
	if r.e.onCallNode(mute, func(*waBinary.Node) { acked.Add(1) }) != nil {
		t.Fatal("not held")
	}
	time.Sleep(300 * time.Millisecond)
	if r.e.isPending("R1") {
		t.Fatal("rang on past the limit")
	}
	waitCount(t, &acked, 1)
	if !strings.Contains(r.told(), `"reason":"rang out here"`) {
		t.Fatalf("not told: %s", r.told())
	}
}

// Placed here (an own-number test of 7 Dec): the callee's WhatsApp Desktop turned the call down for itself
// (busy) within a second, and meowcaller ended our side while the callee's phone rang on. Now a linked device's
// busy reject is screened from meowcaller while the call rings; a decline (no reason) on the phone (device 0)
// or on a linked device (the callee's phone stopped ringing on it) still ends it.
func TestAPlacedCallOutlivesOneOfTheCalleesDevicesBeingBusy(t *testing.T) {
	r := newHoldRig(t)
	us := lidOf("333", 0)
	for _, id := range []string{"P1", "P4"} {
		placed := &liveCall{call: &meowcaller.Call{}, out: true}
		placed.taken.Store(true)
		r.e.mu.Lock()
		r.e.calls[id] = placed
		r.e.mu.Unlock()
	}
	r.deliver("reject", "P1", lidOf("222", 35), us, waBinary.Attrs{"count": "0", "reason": "busy"})
	if saw := r.meowcallerSaw(); len(saw) != 0 {
		t.Fatalf("a linked device's busy reject reached meowcaller: %v", saw)
	}
	r.deliver("reject", "P1", lidOf("222", 0), us, nil)
	if saw := r.meowcallerSaw(); len(saw) != 1 || saw[0] != "reject:P1" {
		t.Fatalf("the callee's decline on the phone did not reach meowcaller: %v", saw)
	}
	r.deliver("reject", "P4", lidOf("222", 35), us, waBinary.Attrs{"count": "0"})
	if saw := r.meowcallerSaw(); len(saw) != 2 || saw[1] != "reject:P4" {
		t.Fatalf("the callee's decline on Desktop did not reach meowcaller: %v", saw)
	}
}

// A placed call that rings with no answer is hung up after placedRingLimit; one that was picked up is not.
func TestAPlacedCallRingsAtMostTheLimit(t *testing.T) {
	limit := placedRingLimit
	placedRingLimit = 50 * time.Millisecond
	defer func() { placedRingLimit = limit }()
	e := &callEngine{calls: map[string]*liveCall{}, pending: map[string]*pendingCall{}}
	ringing := &liveCall{call: &meowcaller.Call{}, out: true}
	answered := &liveCall{call: &meowcaller.Call{}, out: true}
	answered.peerAccepted.Store(true)
	e.limitRinging(ringing)
	e.limitRinging(answered)
	time.Sleep(200 * time.Millisecond)
	if !ringing.done.Load() {
		t.Fatal("rang on past the limit")
	}
	if answered.done.Load() {
		t.Fatal("a picked-up call was hung up")
	}
}

func TestOnlyTheLinkedDevicesRejectIsForItself(t *testing.T) {
	for _, c := range []struct {
		from types.JID
		want bool
	}{
		{ourDesktop, true}, {ourPhone, false},
		{types.JID{User: "222", Device: 3, Server: types.DefaultUserServer}, true},
		{types.JID{User: "C1", Server: "call"}, false},
	} {
		if got := deviceOnly(c.from); got != c.want {
			t.Errorf("deviceOnly(%s) = %v", c.from, got)
		}
	}
}

// The trace of a call stanza names what it is and never carries a phone number, a push name or content.
func TestTheStanzaTraceKeepsPersonalDataOut(t *testing.T) {
	n := &waBinary.Node{Tag: "call", Attrs: waBinary.Attrs{"from": ourDesktop, "notify": "A Name", "platform": "windows", "id": "X"},
		Content: []waBinary.Node{{Tag: "reject", Attrs: waBinary.Attrs{"call-id": "C1", "reason": "busy",
			"call-creator": types.JID{User: "15557000000", Server: types.DefaultUserServer}, "caller_pn": "15557000000@s.whatsapp.net"},
			Content: []waBinary.Node{{Tag: "enc", Content: []byte("secret")}}}}}
	s := stanzaShape(n)
	for _, bad := range []string{"A Name", "15557000000", "secret"} {
		if strings.Contains(s, bad) {
			t.Fatalf("%q in %q", bad, s)
		}
	}
	for _, want := range []string{"from=111:35@lid", "platform=windows", "| reject", "reason=busy", "call-creator=<pn>", "[enc]"} {
		if !strings.Contains(s, want) {
			t.Fatalf("%q missing from %q", want, s)
		}
	}
}

// Picked up on the callee's device 36: the terminate names every other device of the callee, with the
// reason WhatsApp's own callers give, and is addressed to the person as the offer is.
func TestTheCalleesOtherDevicesAreToldByName(t *testing.T) {
	devs := []types.JID{lidOf("222", 0), lidOf("222", 35), lidOf("222", 36)}
	n, count := devicesTerminate("P2", lidOf("222", 0), lidOf("111", 1), "accepted_elsewhere", devs, lidOf("222", 36))
	if count != 2 {
		t.Fatalf("named %d devices", count)
	}
	if n.Tag != "call" || n.Attrs["to"] != lidOf("222", 0) {
		t.Fatalf("addressed %v", n.Attrs)
	}
	term := n.GetChildren()[0]
	if term.Tag != "terminate" || term.Attrs["reason"] != "accepted_elsewhere" || term.Attrs["call-id"] != "P2" || term.Attrs["call-creator"] != lidOf("111", 1) {
		t.Fatalf("terminate %v", term.Attrs)
	}
	dest := term.GetChildren()
	if len(dest) != 1 || dest[0].Tag != "destination" || len(dest[0].GetChildren()) != 2 {
		t.Fatalf("destination %v", dest)
	}
	for _, to := range dest[0].GetChildren() {
		if to.Attrs["jid"] == lidOf("222", 36) {
			t.Fatal("the device that picked up was told to stop")
		}
	}
	// Hung up before anyone picked up: every device, no reason.
	n, count = devicesTerminate("P2", lidOf("222", 0), lidOf("111", 1), "", devs, types.EmptyJID)
	if _, has := n.GetChildren()[0].Attrs["reason"]; count != 3 || has {
		t.Fatalf("hang-up named %d devices, reason present %v", count, has)
	}
}

// A placed call's <ack> carries the caller's relays: logged by name with their marks (PRP 001C, the relay a
// caller and its callee each pick), handed on to meowcaller unchanged; any other ack gives no line.
func TestThePlacedCallsAckRelaysAreLogged(t *testing.T) {
	te := func(name, fna, auth string, addr []byte) waBinary.Node {
		return waBinary.Node{Tag: "te2", Attrs: waBinary.Attrs{"relay_name": name, "is_fna": fna, "auth_token_id": auth, "token_id": "0"}, Content: addr}
	}
	v4, v6 := []byte{1, 2, 3, 4, 0, 1}, make([]byte, 18)
	ack := &waBinary.Node{Tag: "ack", Attrs: waBinary.Attrs{"class": "call", "type": "offer", "id": "X"},
		Content: []waBinary.Node{{Tag: "relay", Attrs: waBinary.Attrs{"call-id": "P3"}, Content: []waBinary.Node{
			{Tag: "key", Content: []byte("k")}, te("fna1c02", "1", "0", v4), te("fna1c02", "1", "0", v6), te("rly2c01", "0", "2", v4)}}}}
	line := callAckRelays(ack)
	if want := "calls: P3 <ack offer> relays: fna1c02(fna) fna1c02(fna)(v6) rly2c01(auth)"; line != want {
		t.Fatalf("got  %q\nwant %q", line, want)
	}
	if callAckRelays(&waBinary.Node{Tag: "ack", Attrs: waBinary.Attrs{"class": "message"}}) != "" {
		t.Fatal("a message ack gave a line")
	}
	r := newHoldRig(t)
	if !callHookInstalled(r.c) {
		t.Fatal("the ack handler is gone after the wrap")
	}
}

// 7 Dec: the ack of every call placed from one of the two test numbers listed fna1c02 (FNA, no auth token) before
// rly2c01 and rly3c01 (auth); meowcaller as caller took rly2c01 while the callee (meowcaller, WhatsApp Desktop)
// took fna1c02, and no audio crossed. The ack meowcaller now gets keeps only the FNA endpoints (and the key and
// tokens), so its pick falls on fna1c02; the original ack is left as it was. No FNA relay: nothing changes.
func TestAPlacedCallUsesTheFNARelayItsCalleeIsToldAbout(t *testing.T) {
	te := func(name, fna, auth, token string, addr []byte) waBinary.Node {
		return waBinary.Node{Tag: "te2", Attrs: waBinary.Attrs{"relay_name": name, "is_fna": fna, "auth_token_id": auth, "token_id": token}, Content: addr}
	}
	v4, v6 := []byte{1, 2, 3, 4, 0, 1}, make([]byte, 18)
	relay := func(kids ...waBinary.Node) *waBinary.Node {
		all := append([]waBinary.Node{{Tag: "key", Content: []byte("k")}, {Tag: "token", Attrs: waBinary.Attrs{"id": "0"}, Content: []byte("t0")},
			{Tag: "token", Attrs: waBinary.Attrs{"id": "1"}, Content: []byte("t1")}}, kids...)
		return &waBinary.Node{Tag: "ack", Attrs: waBinary.Attrs{"class": "call", "type": "offer", "id": "X"},
			Content: []waBinary.Node{{Tag: "relay", Attrs: waBinary.Attrs{"call-id": "P5"}, Content: all}, {Tag: "voip_settings"}}}
	}
	ack := relay(te("fna1c02", "1", "0", "0", v4), te("fna1c02", "1", "0", "0", v6), te("rly2c01", "0", "2", "1", v4), te("rly3c01", "0", "2", "1", v4))
	got, name := fnaOnly(ack)
	if got == nil || name != "fna1c02" {
		t.Fatalf("no FNA rewrite: %v %q", got, name)
	}
	var te2 []string
	for _, k := range findRelayNode(got).GetChildren() {
		if k.Tag == "te2" {
			te2 = append(te2, attrText(k.Attrs["relay_name"]))
		}
	}
	if strings.Join(te2, " ") != "fna1c02 fna1c02" || len(findRelayNode(got).GetChildren()) != 5 || len(got.GetChildren()) != 2 {
		t.Fatalf("rewritten relay: %v", findRelayNode(got).GetChildren())
	}
	if findRelayNode(got).Attrs["call-id"] != "P5" {
		t.Fatal("the call id is gone")
	}
	if len(findRelayNode(ack).GetChildren()) != 7 {
		t.Fatal("the original ack was changed")
	}
	// The list of a call placed from the other test number (no FNA relay): meowcaller keeps its own choice.
	if got, _ := fnaOnly(relay(te("rly2c01", "0", "2", "1", v4), te("rly3c01", "0", "2", "1", v4))); got != nil {
		t.Fatal("rewrote an ack with no FNA relay")
	}
	// An FNA relay with no IPv4 endpoint, or whose token is missing, is not one meowcaller could allocate on.
	if got, _ := fnaOnly(relay(te("fna1c02", "1", "0", "0", v6), te("rly2c01", "0", "2", "1", v4))); got != nil {
		t.Fatal("rewrote to an IPv6-only FNA relay")
	}
	if got, _ := fnaOnly(relay(te("fna1c02", "1", "0", "7", v4), te("rly2c01", "0", "2", "1", v4))); got != nil {
		t.Fatal("rewrote to an FNA relay with no token")
	}
	if got, _ := fnaOnly(&waBinary.Node{Tag: "ack", Attrs: waBinary.Attrs{"class": "call", "type": "accept"}, Content: ack.Content}); got != nil {
		t.Fatal("rewrote an ack that is not an offer's")
	}
}

// A decline goes to the device that calls, as in WhatsApp's own: without it a caller on a linked device rings on (live, 25 Dec).
func TestRejectNamesTheCallingDevice(t *testing.T) {
	caller := lidOf("111", 1)
	n := rejectNode(caller, "C9", "ID1")
	kid := n.GetChildren()[0]
	if n.Attrs["to"] != caller || kid.Attrs["call-creator"] != caller || kid.Attrs["count"] != "0" || kid.Attrs["call-id"] != "C9" || n.Attrs["id"] != "ID1" {
		t.Fatalf("%v", n)
	}
}

// The callee's phone (device 0) cannot read the key: nobody declined, the other devices ring on (17 Dec: the call was ended).
func TestADeviceThatCannotReadTheKeyDeclinesNothing(t *testing.T) {
	r := newHoldRig(t)
	placed := &liveCall{call: &meowcaller.Call{}, out: true}
	placed.taken.Store(true)
	r.e.mu.Lock()
	r.e.calls["K1"] = placed
	r.e.mu.Unlock()
	registration := waBinary.Node{Tag: "registration", Content: []byte{0, 0, 1, 2}}
	r.deliver("reject", "K1", lidOf("222", 0), lidOf("333", 0), waBinary.Attrs{"count": "5", "reason": "enc"}, registration)
	r.deliver("offer", "K2", callerDevice, callerUser, nil)
	r.deliver("reject", "K2", ourPhone, callerUser, waBinary.Attrs{"count": "1", "reason": "enc"}, registration)
	if saw := r.meowcallerSaw(); len(saw) != 0 {
		t.Fatalf("taken for a decline: %v", saw)
	}
	if !r.e.isPending("K2") {
		t.Fatal("our phone could not read the key, and the ringing here ended")
	}
}

func TestAskingForAKeyAgain(t *testing.T) {
	caller := lidOf("111", 1)
	n := encRejectNode(caller, caller, "K3", 2, 0x01020304, "ID1")
	kid := n.GetChildren()[0]
	if n.Attrs["to"] != caller || kid.Tag != "reject" || kid.Attrs["reason"] != "enc" || kid.Attrs["count"] != "2" || kid.Attrs["call-creator"] != caller {
		t.Fatalf("%v", n)
	}
	if reg := kid.GetChildren()[0]; reg.Tag != "registration" || !bytes.Equal(reg.Content.([]byte), []byte{1, 2, 3, 4}) {
		t.Fatalf("%v", reg)
	}
}

// 25 Dec: the callee's Desktop woke up 6 s after the phone had answered and rang on for 27 minutes.
func TestADeviceThatBeginsToRingLateIsToldToStop(t *testing.T) {
	phone, desktop := lidOf("222", 0), lidOf("222", 35)
	call := func(r *holdRig, id string) *liveCall {
		lc := &liveCall{call: &meowcaller.Call{}, out: true}
		lc.taken.Store(true)
		r.e.mu.Lock()
		r.e.calls[id] = lc
		r.e.mu.Unlock()
		return lc
	}
	late := func(r *holdRig, id string, from types.JID, want bool, reason string) {
		t.Helper()
		if why, is := r.e.lateFor(id, from); is != want || is && why != reason {
			t.Fatalf("%s: late %v %q, want %v %q", from, is, why, want, reason)
		}
	}
	preaccept := func(r *holdRig, id string, from types.JID) {
		r.e.peerPreaccepted(types.BasicCallMeta{CallID: id, From: from})
	}
	// A Call made in a test has the id "", so that is the id the engine files its end under.
	r := newHoldRig(t)
	lc := call(r, "")
	preaccept(r, "", phone)
	if !lc.ringing.Load() {
		t.Fatal("a device in time did not make the call ring")
	}
	late(r, "", desktop, false, "")
	lc.peerDevice.Store(&phone)
	lc.peerAccepted.Store(true)
	late(r, "", desktop, true, "accepted_elsewhere")
	late(r, "", phone, false, "")
	late(r, "", types.JID{User: "15557000000", Server: types.DefaultUserServer}, false, "") // the same phone by its number
	r.e.ended(lc, "hung up here")
	late(r, "", desktop, true, "accepted_elsewhere")

	r = newHoldRig(t)
	r.e.ended(call(r, ""), "hung up here")
	late(r, "", desktop, true, "")

	r = newHoldRig(t)
	r.e.ended(call(r, ""), "rejected")
	late(r, "", desktop, true, "rejected_elsewhere")

	// A call that rang here is nobody's to stop, during it or after it, nor is one never heard of.
	r = newHoldRig(t)
	in := call(r, "")
	in.out = false
	late(r, "", desktop, false, "")
	r.e.ended(in, "ended")
	late(r, "", desktop, false, "")
	late(r, "never", desktop, false, "")

	// The event itself: a late device does not make an answered call ring again.
	r = newHoldRig(t)
	lc = call(r, "P9")
	lc.peerDevice.Store(&phone)
	preaccept(r, "P9", desktop)
	if lc.ringing.Load() {
		t.Fatal("a late device made an answered call ring")
	}
}
