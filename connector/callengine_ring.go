package main

import (
	"context"
	"errors"
	"reflect"
	"strconv"
	"time"
	"unsafe"

	"github.com/purpshell/meowcaller/signaling"
	"go.mau.fi/whatsmeow"
	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/types"
)

/*
Ringing stops everywhere once a call placed here is picked up or given up (PRP 001C, 2026-12-07).

A WhatsApp caller ends the ringing on the callee's other devices itself: every pick-up on the phone that this
PC saw came with a <terminate reason="accepted_elsewhere"> from the caller's device. meowcaller as caller
sends none, and its hang-up goes to the person with no device named, which reached no device (live tests of
2026-12-07: the callee's WhatsApp Desktop kept the call ringing for 5 to 10 minutes after the caller had hung
up or the callee's phone had rung out, and meanwhile turned every new call down with reject reason=busy;
a contact's linked device rang on for 44 s after a hang-up here). So a call
placed here tells every device of the callee, by name, in a <destination> as the offer itself does: when
one device picks up, all the others get the accepted_elsewhere terminate; when it is hung up or rings out
before anyone picks up, all of them get a terminate.
*/

// Logs the relays in the <ack> of a placed call's offer (the caller's relay allocation; meowcaller picks its
// relay from it), and makes a placed call allocate on the FNA relay when the ack names one (fnaOnly). Beside
// the relays the callee's offer lists (logged when it rings, callengine_hold.go), the log shows whether caller
// and callee were pointed at the same relay. A failure to install leaves meowcaller's own choice in place.
func (e *callEngine) wrapAckNodes(c *whatsmeow.Client) error {
	field := reflect.ValueOf(c).Elem().FieldByName("nodeHandlers")
	if !field.IsValid() || field.Kind() != reflect.Map || !field.CanAddr() {
		return errors.New("no node handler table")
	}
	handlers := reflect.NewAt(field.Type(), unsafe.Pointer(field.UnsafeAddr())).Elem()
	inner := handlers.MapIndex(reflect.ValueOf("ack"))
	if !inner.IsValid() || inner.IsNil() {
		return errors.New("no <ack> handler")
	}
	wrapped := reflect.MakeFunc(field.Type().Elem(), func(args []reflect.Value) []reflect.Value {
		if n, ok := args[1].Interface().(*waBinary.Node); ok && n != nil {
			if line := callAckRelays(n); line != "" {
				logf("%s", line)
			}
			if fna, name := fnaOnly(n); fna != nil {
				logf("calls: %s placed: allocating on %s, the FNA relay the callee is told the caller uses", attrText(findRelayNode(n).Attrs["call-id"]), name)
				args = []reflect.Value{args[0], reflect.ValueOf(fna)}
			}
		}
		inner.Call(args)
		return nil
	})
	handlers.SetMapIndex(reflect.ValueOf("ack"), wrapped)
	return nil
}

// The log line for a call <ack> that carries relays, "" for any other ack.
func callAckRelays(n *waBinary.Node) string {
	if attrText(n.Attrs["class"]) != "call" {
		return ""
	}
	r := findRelayNode(n)
	if r == nil {
		return ""
	}
	return "calls: " + attrText(r.Attrs["call-id"]) + " <ack " + attrText(n.Attrs["type"]) + "> relays: " + relaySummary(n)
}

/*
The relay of a placed call (PRP 001C, 2026-12-07). The <ack> of our offer and the callee's <offer> carry the same
relay list. When the server marks one relay is_fna, a callee allocates on it: meowcaller as callee does (its rule:
"the caller's uplink lands on the FNA relay"), and so did WhatsApp Desktop (a test of 7 Dec: it answered, its
timer ran, and its voip log said "No data from UDP relay" throughout). meowcaller as CALLER picks the first
non-FNA relay with an auth token instead, so caller and callee sat on two relays and no audio crossed: every
own-number call from the test number whose list marked a relay FNA, and probably a call to a contact on WhatsApp
Web that was picked up with no audio.
Calls whose list has no FNA relay met on the same relay and worked. So a placed call's ack reaches meowcaller
with only the FNA endpoints in its relay, and meowcaller's own choice falls on the FNA one. Unchanged when the
list has no FNA relay, or the FNA relay has no IPv4 endpoint or no token.
*/

// A copy of a call offer's <ack> whose <relay> keeps, of the te2 endpoints, only those marked is_fna; nil when
// it is not such an ack or there is no usable FNA endpoint. Also the FNA relay's name.
func fnaOnly(ack *waBinary.Node) (*waBinary.Node, string) {
	if attrText(ack.Attrs["class"]) != "call" || attrText(ack.Attrs["type"]) != "offer" {
		return nil, ""
	}
	cp, name := keepFNA(*ack)
	if name == "" {
		return nil, ""
	}
	return &cp, name
}

func keepFNA(n waBinary.Node) (waBinary.Node, string) {
	kids, ok := n.Content.([]waBinary.Node)
	if !ok {
		return n, ""
	}
	if n.Tag != "relay" {
		for i, k := range kids {
			if nk, name := keepFNA(k); name != "" {
				out := append([]waBinary.Node(nil), kids...)
				out[i] = nk
				n.Content = out
				return n, name
			}
		}
		return n, ""
	}
	tokens := map[string]bool{}
	count := 0
	for _, k := range kids {
		if k.Tag == "token" {
			id, has := k.Attrs["id"].(string)
			if !has {
				id = strconv.Itoa(count)
			}
			tokens[id] = true
			count++
		}
	}
	name := ""
	for _, k := range kids {
		addr, _ := k.Content.([]byte)
		if k.Tag == "te2" && attrText(k.Attrs["is_fna"]) == "1" && len(addr) == 6 && tokens[attrText(k.Attrs["token_id"])] {
			name = attrText(k.Attrs["relay_name"])
			break
		}
	}
	if name == "" {
		return n, ""
	}
	out := make([]waBinary.Node, 0, len(kids))
	for _, k := range kids {
		if k.Tag != "te2" || attrText(k.Attrs["is_fna"]) == "1" {
			out = append(out, k)
		}
	}
	n.Content = out
	return n, name
}

// The devices the offer went to (meowcaller asked for the same list a moment before): read once, after placing.
func (e *callEngine) notePeerDevices(lc *liveCall) {
	if e.cli == nil || lc.call == nil {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	devs, err := e.cli.GetUserDevices(ctx, []types.JID{lc.call.Peer()})
	if err != nil {
		logf("calls: %s the callee's devices: %v", lc.call.ID(), err)
		return
	}
	lc.peerDevices.Store(&devs)
}

// Sends one <terminate> (with reason, when not "") to every device of the callee except "except". Once per
// call: the first of pick-up, hang-up here or any other end says it.
func (e *callEngine) endOnDevices(lc *liveCall, reason string, except types.JID) {
	if e.cli == nil || lc.call == nil || lc.othersTold.Swap(true) {
		return
	}
	if lc.peerDevices.Load() == nil {
		e.notePeerDevices(lc)
	}
	var devs []types.JID
	if p := lc.peerDevices.Load(); p != nil {
		devs = *p
	}
	n, count := devicesTerminate(lc.call.ID(), lc.call.Peer().ToNonAD(), e.cli.Store.GetLID(), reason, devs, except)
	if count == 0 {
		return
	}
	n.Attrs["id"] = e.cli.GenerateMessageID()
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	err := e.cli.DangerousInternals().SendNode(ctx, n)
	logf("calls: %s told %d device(s) of the callee: terminate %s (err=%v)", lc.call.ID(), count, firstNonEmpty(reason, "(hung up)"), err)
}

// The terminate stanza, as WhatsApp's own clients address it, and how many devices it names.
func devicesTerminate(callID string, to, creator types.JID, reason string, devices []types.JID, except types.JID) (waBinary.Node, int) {
	var targets []types.JID
	for _, d := range devices {
		if !except.IsEmpty() && d.User == except.User && d.Device == except.Device && d.Server == except.Server {
			continue
		}
		targets = append(targets, d)
	}
	p := &signaling.TerminateParams{CallID: callID, To: to, CallCreator: creator, TargetDevices: targets}
	if reason != "" {
		p.Reason = &reason
	}
	return signaling.BuildTerminate(p), len(targets)
}

/*
A device that was asleep (a WhatsApp Desktop that wakes up) gets the offer late, after the others were told, says
<preaccept> and rings without end: on 2026-12-25 one woke up 6 s after the call was answered and rang for 27 minutes.
So every device that begins to ring for a call placed here that was answered on another one, or is over, is told to stop.
*/

// Tells the device that sent this <preaccept> to stop ringing when it is too late, and says whether it was.
func (e *callEngine) stopLate(m types.BasicCallMeta) bool {
	why, late := e.lateFor(m.CallID, m.From)
	if !late || e.cli == nil {
		return late
	}
	n, _ := devicesTerminate(m.CallID, m.From.ToNonAD(), e.cli.Store.GetLID(), why, []types.JID{m.From}, types.EmptyJID)
	n.Attrs["id"] = e.cli.GenerateMessageID()
	go func() { // not on the thread that reads the events
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		defer cancel()
		err := e.cli.DangerousInternals().SendNode(ctx, n)
		logf("calls: %s device %d began to ring late: terminate %s (err=%v)", m.CallID, m.From.Device, firstNonEmpty(why, "(hung up)"), err)
	}()
	return true
}

// Whether a device that begins to ring now is too late, and the reason it is given.
func (e *callEngine) lateFor(callID string, from types.JID) (string, bool) {
	if from.IsEmpty() {
		return "", false
	}
	if lc := e.get(callID); lc != nil {
		if !lc.out {
			return "", false
		}
		if _, group := lc.call.GroupState(); group {
			return "", false // somebody was added: that person's devices are meant to ring
		}
		if d := lc.peerDevice.Load(); d != nil {
			// By the device number alone: the same device may be named by its phone number once and by its LID once.
			return "accepted_elsewhere", d.Device != from.Device
		}
		return "", lc.othersTold.Load() // being hung up at this moment
	}
	why, over := e.over.Load(callID)
	if !over {
		return "", false
	}
	return why.(string), true
}
