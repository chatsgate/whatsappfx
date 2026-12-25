package main

import (
	"context"
	"errors"
	"reflect"
	"time"
	"unsafe"

	"github.com/purpshell/meowcaller/signaling"
	"go.mau.fi/whatsmeow"
	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/types"
)

/*
The answer of an incoming call, and mute_v2 both ways.

meowcaller sends its <accept> only when the caller's FIRST <mute_v2> arrives after Answer. A caller sends
that mute_v2 early, while the call still rings, so a call answered by a person (seconds later) was never
accepted: the caller rang on and our side sat on "connecting". So a mute_v2 that comes while a call rings
here is held back (not handled, not yet acked) and handed to meowcaller right after its Answer, which then
sends the accept exactly as it would have; it is also handed on, unanswered, when the call ends, so every
stanza is acked once. A caller that sends no mute_v2 at all (meowcaller itself, as caller) gets our own
accept, built like meowcaller's, after acceptFallback.

Exactly one accept goes out: who sends it is settled under callEngine.mu. Once ours has gone, meowcaller still
waits for a mute_v2 and would send a second accept on the caller's next mute (seen live, 2026-12-06); so from
then on a mute_v2 reaches meowcaller without its call id (whatsmeow still acks it) and the other side's mute
is reported from here.

Our side sends mute_v2 too, on every mute and unmute once the call is picked up, so the other side sees the
microphone state. Sent while ringing, to the person rather than a device, it reached no device (seen live).

A one-to-one call, once picked up, is between two devices. Every other device that rang for it (the callee's
second linked device, our own number's other devices) may still send a <terminate> or <reject> for it, late:
seen live on 2026-12-06, the callee's other linked device sent a terminate 26 s into a call it was not part
of. meowcaller knows a call by its id alone, so it ended the caller's side on it, silently: nothing went to
the device that was in the call, whose call ran on with no audio until hung up by hand. Such a stanza now
reaches meowcaller without its call id (whatsmeow still acks it; the session does not record it), and the
call is left alone. Only a stanza from another device of the same kind of address (both LID, or both phone
number) is judged stray; anything we cannot compare is handed on as before.
*/

const acceptFallback = 2 * time.Second

// Wraps the <call> handler meowcaller installed (it runs first, then meowcaller's, then whatsmeow's).
func (e *callEngine) wrapCallNodes(c *whatsmeow.Client) error {
	field := reflect.ValueOf(c).Elem().FieldByName("nodeHandlers")
	if !field.IsValid() || field.Kind() != reflect.Map || !field.CanAddr() {
		return errors.New("no node handler table")
	}
	handlers := reflect.NewAt(field.Type(), unsafe.Pointer(field.UnsafeAddr())).Elem()
	inner := handlers.MapIndex(reflect.ValueOf("call"))
	if !inner.IsValid() || inner.IsNil() {
		return errors.New("no <call> handler")
	}
	wrapped := reflect.MakeFunc(field.Type().Elem(), func(args []reflect.Value) []reflect.Value {
		pass := func(n *waBinary.Node) { inner.Call([]reflect.Value{args[0], reflect.ValueOf(n)}) }
		if n := e.onCallNode(args[1].Interface().(*waBinary.Node), pass); n != nil {
			pass(n)
		}
		return nil
	})
	handlers.SetMapIndex(reflect.ValueOf("call"), wrapped)
	return nil
}

// Logs every call stanza by kind (never its content) and decides about an incoming call's mute_v2: held while
// the call rings (handed on later through pass), or stripped of its call id once our own accept went out.
// Answers the node to hand on now, nil when it is held.
func (e *callEngine) onCallNode(node *waBinary.Node, pass func(*waBinary.Node)) *waBinary.Node {
	kids := node.GetChildren()
	if len(kids) == 0 {
		return node
	}
	tag, ag := kids[0].Tag, kids[0].AttrGetter()
	id := ag.OptionalString("call-id")
	if tag == "terminate" || tag == "reject" {
		logf("calls: %s <%s> from %s {%s}", id, tag, node.AttrGetter().OptionalJIDOrEmpty("from"), stanzaShape(node))
		if id == "" {
			return node
		}
		return e.strayEnd(node, id, tag)
	}
	relays := ""
	if findRelayNode(node) != nil {
		relays = " relays: " + relaySummary(node)
	}
	logf("calls: %s <%s> {%s}%s", id, tag, stanzaShape(node), relays)
	if tag != "mute_v2" || id == "" {
		return node
	}
	if e.holdNode(id, node, pass) {
		logf("calls: %s mute_v2 held until the call is answered here", id)
		return nil
	}
	e.mu.Lock()
	lc := e.calls[id]
	switch {
	case lc == nil || lc.out || lc.done.Load():
		e.mu.Unlock()
		return node
	case !lc.answered:
		lc.held = append(lc.held, func() { pass(node) })
		e.mu.Unlock()
		logf("calls: %s mute_v2 held until the call is answered here", id)
		return nil
	case lc.selfAccepted:
		e.mu.Unlock()
		e.peerMute(lc, ag.OptionalString("mute-state") == "1")
		return withoutCallID(node)
	default:
		lc.muteSeen = true
		e.mu.Unlock()
		return node
	}
}

// A <terminate> or <reject> for a call in progress here, from a device that is not in it: handed on without
// its call id, so meowcaller does not end the call. Anything else is handed on as it came.
func (e *callEngine) strayEnd(node *waBinary.Node, id, tag string) *waBinary.Node {
	from := node.AttrGetter().OptionalJIDOrEmpty("from")
	e.mu.Lock()
	lc := e.calls[id]
	e.mu.Unlock()
	if lc == nil || lc.done.Load() || from.IsEmpty() {
		return node
	}
	dev, inCall := e.callDevice(id, lc)
	if !inCall || from.Server != dev.Server || (from.User == dev.User && from.Device == dev.Device) {
		return node
	}
	logf("calls: %s <%s> from %s, a device not in the call (that is %s): ignored", id, tag, from, dev)
	return withoutCallID(node)
}

// The other side's device in a picked-up one-to-one call: the device that accepted a call placed here, or
// the device that rang a call answered here. Not known (false) while the call rings.
func (e *callEngine) callDevice(id string, lc *liveCall) (types.JID, bool) {
	if lc.out {
		if d := lc.peerDevice.Load(); d != nil {
			return *d, true
		}
		return types.JID{}, false
	}
	if !lc.taken.Load() {
		return types.JID{}, false
	}
	if m, ok := e.offers.Load(id); ok {
		if from := m.(types.BasicCallMeta).From; !from.IsEmpty() {
			return from, true
		}
	}
	return types.JID{}, false
}

func withoutCallID(node *waBinary.Node) *waBinary.Node {
	kid := node.GetChildren()[0]
	attrs := waBinary.Attrs{}
	for k, v := range kid.Attrs {
		if k != "call-id" {
			attrs[k] = v
		}
	}
	kid.Attrs = attrs
	cp := *node
	cp.Content = []waBinary.Node{kid}
	return &cp
}

func release(held []func()) {
	if len(held) > 0 {
		go func() {
			for _, f := range held {
				f()
			}
		}()
	}
}

// Right after meowcaller's Answer: hands it the held mute_v2 (it then sends the accept), or arms ours.
func (e *callEngine) answered(lc *liveCall) {
	e.mu.Lock()
	lc.answered = true
	held := lc.held
	lc.held = nil
	lc.muteSeen = len(held) > 0
	e.mu.Unlock()
	if len(held) > 0 {
		release(held)
		return
	}
	time.AfterFunc(acceptFallback, func() {
		e.mu.Lock()
		ours := !lc.done.Load() && !lc.muteSeen
		lc.selfAccepted = ours
		e.mu.Unlock()
		if !ours {
			return
		}
		logf("calls: %s no mute_v2 from the caller; sending the accept from here", lc.call.ID())
		if err := e.sendAccept(lc); err != nil {
			logf("calls: %s accept failed: %v", lc.call.ID(), err)
		}
	})
}

// meowcaller's own accept (engine.sendAccept): one audio rate, net, encopt and the same metadata.
func (e *callEngine) sendAccept(lc *liveCall) error {
	to, creator := e.peerOf(lc)
	n := signaling.BuildAccept(&signaling.AcceptParams{CallID: lc.call.ID(), To: to, CallCreator: creator,
		AudioRates: []string{"16000"}, Metadata: waBinary.Attrs{"peer_abtest_bucket_id_list": "125208,94276"}})
	n.Attrs["id"] = e.cli.DangerousInternals().GenerateRequestID()
	return e.cli.DangerousInternals().SendNode(context.Background(), n)
}

// Tells the other side whether our microphone is muted.
func (e *callEngine) sendMute(lc *liveCall, muted bool) error {
	state := "0"
	if muted {
		state = "1"
	}
	to, creator := e.peerOf(lc)
	n := signaling.BuildMuteV2(lc.call.ID(), to, creator, state)
	n.Attrs["id"] = e.cli.GenerateMessageID()
	return e.cli.DangerousInternals().SendNode(context.Background(), n)
}

// Where a call's stanzas go and who created it: for a call placed here, the device that picked up (or
// the person, before that) and our own LID; for one that rang here, the calling device and its creator.
func (e *callEngine) peerOf(lc *liveCall) (types.JID, types.JID) {
	if lc.out {
		to := lc.call.Peer()
		if d := lc.peerDevice.Load(); d != nil {
			to = *d
		}
		return to, e.cli.Store.GetLID()
	}
	if m, ok := e.offers.Load(lc.call.ID()); ok {
		meta := m.(types.BasicCallMeta)
		return meta.From, meta.CallCreator
	}
	return lc.call.Peer(), lc.call.Peer()
}

// From the session's own call events (they run before meowcaller's).
func (e *callEngine) noteOffer(m types.BasicCallMeta) {
	e.offers.Store(m.CallID, m)
}

func (e *callEngine) peerPreaccepted(m types.BasicCallMeta) {
	if e.stopLate(m) {
		return
	}
	if lc := e.get(m.CallID); lc != nil && lc.out && !lc.ringing.Swap(true) {
		e.refresh(lc, nil)
	}
}

// A mute_v2 only once the call is picked up: before that it reaches no device.
func (e *callEngine) pickedUp(lc *liveCall) bool {
	if lc.out {
		return lc.peerAccepted.Load()
	}
	return lc.taken.Load()
}

func (e *callEngine) peerAccepted(m types.BasicCallMeta) {
	if lc := e.get(m.CallID); lc != nil && lc.out && !m.From.IsEmpty() {
		from := m.From
		lc.peerDevice.Store(&from)
		go e.endOnDevices(lc, "accepted_elsewhere", from) // as WhatsApp's own callers do: the others stop ringing
	}
}
