package main

import (
	"context"
	"errors"
	"reflect"
	"sort"
	"strings"
	"time"
	"unsafe"

	"github.com/purpshell/meowcaller/signaling"
	"go.mau.fi/whatsmeow"
	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

/*
While a call rings here, nothing about it leaves this PC (PRP 001C, 2026-12-07).

meowcaller answers every incoming offer at once with a <preaccept> and then answers the caller's <relaylatency>
probes: this PC took part in every call that rang the number, before anyone had decided anything. With the
phone and WhatsApp Desktop linked to the same number, incoming calls broke: WhatsApp Desktop turned calls down
within a second far more often while that went on (6 of 32 offers against 3 of 353 before), and a caller on
WhatsApp Web ends the call on that first device's <reject>, so the phone rang on and could not pick up.

So the offer is kept from meowcaller (the session still sees it, journals it and raises the card) and handed
to it, with the relay stanzas that came meanwhile, only when the person presses Answer here: then the
preaccept, the relay answers and the accept go out together, as from a device that was picked up a little
late. A call that is not answered here never reaches meowcaller at all.

The second half: a linked device's <reject reason="busy"> is that device saying "not here". The phone and
WhatsApp's own clients ring on after it (seen 26 Nov, 2 Dec, 6 Dec: the phone picked up 9-17 s later), and so
does this PC now; it is journalled as "devreject" and changes nothing. A reject with no reason is the person
pressing Decline, on the phone or on a linked device: in a test of 7 Dec a Decline on WhatsApp Desktop stopped
the phone's ringing within a second, so it ends the ringing here too. The same holds for a call placed here:
one of the callee's linked devices busy does not end it (the callee's phone may still pick up); a decline on
any of them does. Such a call rings at most placedRingLimit.
*/

// An offer held from meowcaller. Under callEngine.mu.
type pendingCall struct {
	offer *events.CallOffer
	chat  string
	held  []any            // relaylatency / transport events for it, in order, for meowcaller after the offer
	nodes []*waBinary.Node // the caller's mute_v2 stanzas, held unacked, for after the answer
	pass  func(*waBinary.Node)
	timer *time.Timer
}

// An incoming call no one ends and no one answers stops ringing here after this long (nothing is sent).
var pendingRingLimit = 90 * time.Second

// A call placed here that no device picks up is hung up after this long, as WhatsApp's own clients do.
var placedRingLimit = 60 * time.Second

// Puts a screen in front of every event handler meowcaller added to the client (those from index "from" on).
func (e *callEngine) screenEvents(c *whatsmeow.Client, from int) error {
	field := reflect.ValueOf(c).Elem().FieldByName("eventHandlers")
	if !field.IsValid() || field.Kind() != reflect.Slice || !field.CanAddr() {
		return errors.New("no event handler list")
	}
	list := reflect.NewAt(field.Type(), unsafe.Pointer(field.UnsafeAddr())).Elem()
	if list.Len() <= from {
		return errors.New("meowcaller added no event handler")
	}
	for i := from; i < list.Len(); i++ {
		fn := list.Index(i).FieldByName("fn")
		if !fn.IsValid() || fn.Kind() != reflect.Func {
			return errors.New("an event handler has no function")
		}
		fn = reflect.NewAt(fn.Type(), unsafe.Pointer(fn.UnsafeAddr())).Elem()
		inner, ok := fn.Interface().(whatsmeow.EventHandlerWithSuccessStatus)
		if !ok {
			return errors.New("an event handler is not of the type expected")
		}
		at := len(e.inner)
		e.inner = append(e.inner, inner)
		fn.Set(reflect.ValueOf(whatsmeow.EventHandlerWithSuccessStatus(func(evt any) bool {
			if e.screen(evt) {
				return e.inner[at](evt)
			}
			return true
		})))
	}
	return nil
}

func eventHandlerCount(c *whatsmeow.Client) int {
	field := reflect.ValueOf(c).Elem().FieldByName("eventHandlers")
	if !field.IsValid() || field.Kind() != reflect.Slice {
		return -1
	}
	return field.Len()
}

// Hands an event to meowcaller's own handlers, past the screen.
func (e *callEngine) toMeowcaller(evt any) {
	for _, h := range e.inner {
		h(evt)
	}
}

// Whether meowcaller may see this event now.
func (e *callEngine) screen(evt any) bool {
	switch ev := evt.(type) {
	case *events.CallOffer:
		if ended, _ := offerEnded(ev.Data); ended {
			e.endPending(ev.CallID, "ended elsewhere")
			return false
		}
		e.hold(ev)
		return false
	case *events.CallRelayLatency:
		return !e.holdEvent(ev.CallID, ev)
	case *events.CallTransport:
		return !e.holdEvent(ev.CallID, ev)
	case *events.CallAccept:
		if e.isPending(ev.CallID) { // picked up on another device of this number
			e.endPending(ev.CallID, "answered elsewhere")
			return false
		}
	case *events.CallTerminate:
		if e.isPending(ev.CallID) {
			if e.ownDevice(ev.From) {
				logf("calls: %s <terminate> from %s (%s), a device of this number, for itself: ringing on", ev.CallID, ev.From, firstNonEmpty(ev.Reason, "no reason"))
			} else {
				e.endPending(ev.CallID, firstNonEmpty(ev.Reason, "ended"))
			}
			return false
		}
	case *events.CallReject:
		forItself := rejectForItself(ev)
		if e.isPending(ev.CallID) {
			switch {
			case forItself:
				logf("calls: %s <reject> from %s, one linked device turning it down for itself (%s): ringing on", ev.CallID, ev.From, rejectReason(ev))
			case deviceOnly(ev.From):
				e.endPending(ev.CallID, "declined on another device")
			default:
				e.endPending(ev.CallID, "declined on the phone")
			}
			return false
		}
		if lc := e.get(ev.CallID); lc != nil && lc.out && !lc.peerAccepted.Load() && forItself {
			logf("calls: %s <reject> from %s, one of the callee's linked devices, for itself (%s): ringing on", ev.CallID, ev.From, rejectReason(ev))
			if unreadableKey(ev) {
				go e.offerAgain(lc, ev)
			}
			return false
		}
	}
	return true
}

// A reject or terminate from a linked device (not the phone, device 0).
func deviceOnly(from types.JID) bool {
	return from.Device != 0 && (from.Server == types.HiddenUserServer || from.Server == types.DefaultUserServer)
}

// A linked device turning a call down for itself: its reject gives a reason (reason="busy": it is in another
// call, or its offer peek refused). The phone rings on after such a reject and may still pick up (seen 26 Nov,
// 2 Dec and 7 Dec). A reject with no reason is the person pressing Decline on that device (WhatsApp Desktop,
// 7 Dec): the phone stopped ringing within a second, so the call is declined everywhere.
func rejectForItself(ev *events.CallReject) bool {
	return unreadableKey(ev) || deviceOnly(ev.From) && rejectReason(ev) != ""
}

func rejectReason(ev *events.CallReject) string {
	if ev.Data == nil {
		return ""
	}
	return ev.Data.AttrGetter().OptionalString("reason")
}

// A device of this PC's own number (any, the phone included).
func (e *callEngine) ownDevice(from types.JID) bool {
	if e.cli == nil || e.cli.Store == nil || from.IsEmpty() {
		return false
	}
	if id := e.cli.Store.ID; id != nil && from.User == id.User && from.Server == id.Server {
		return true
	}
	lid := e.cli.Store.GetLID()
	return !lid.IsEmpty() && from.User == lid.User && from.Server == lid.Server
}

func (e *callEngine) isPending(id string) bool {
	if id == "" {
		return false
	}
	e.mu.Lock()
	defer e.mu.Unlock()
	_, ok := e.pending[id]
	return ok
}

// A new incoming offer: rings here (the daemon is told), meowcaller does not hear of it.
func (e *callEngine) hold(ev *events.CallOffer) {
	if ev.CallID == "" {
		return
	}
	chat := ev.CallCreator.ToNonAD().String()
	if !ev.GroupJID.IsEmpty() {
		chat = ev.GroupJID.String()
	}
	e.mu.Lock()
	if _, dup := e.pending[ev.CallID]; dup || e.calls[ev.CallID] != nil {
		e.mu.Unlock()
		return
	}
	p := &pendingCall{offer: ev, chat: chat}
	p.timer = time.AfterFunc(pendingRingLimit, func() { e.endPending(ev.CallID, "rang out here") })
	e.pending[ev.CallID] = p
	e.mu.Unlock()
	logf("calls: %s ringing (in), held: nothing is sent until it is answered here; relays offered: %s", ev.CallID, relaySummary(ev.Data))
	emit("callstate", map[string]any{"callId": ev.CallID, "chat": chat, "direction": "in", "state": "ringing",
		"taken": false, "video": signaling.OfferHasVideo(ev.Data)})
}

func (e *callEngine) holdEvent(id string, evt any) bool {
	e.mu.Lock()
	defer e.mu.Unlock()
	p := e.pending[id]
	if p == nil {
		return false
	}
	if len(p.held) < 64 {
		p.held = append(p.held, evt)
	}
	return true
}

// A mute_v2 of a held call: kept unacked, like one of a call ringing in meowcaller. True when held.
func (e *callEngine) holdNode(id string, node *waBinary.Node, pass func(*waBinary.Node)) bool {
	e.mu.Lock()
	defer e.mu.Unlock()
	p := e.pending[id]
	if p == nil {
		return false
	}
	p.nodes = append(p.nodes, node)
	p.pass = pass
	return true
}

func (e *callEngine) takePending(id string) *pendingCall {
	e.mu.Lock()
	defer e.mu.Unlock()
	p := e.pending[id]
	if p != nil {
		delete(e.pending, id)
		p.timer.Stop()
	}
	return p
}

// The held call ended without being answered here: the daemon is told, the held stanzas are acked, and
// nothing is sent.
func (e *callEngine) endPending(id, reason string) {
	if p := e.takePending(id); p != nil {
		e.pendingEnded(id, p, reason)
	}
}

func (e *callEngine) pendingEnded(id string, p *pendingCall, reason string) {
	e.offers.Delete(id)
	releaseNodes(p)
	logf("calls: %s ended (in): %s", id, reason)
	emit("callstate", map[string]any{"callId": id, "chat": p.chat, "direction": "in", "state": "ended",
		"reason": reason, "taken": false, "video": false})
}

func releaseNodes(p *pendingCall) {
	if p.pass == nil || len(p.nodes) == 0 {
		return
	}
	var fns []func()
	for _, n := range p.nodes {
		n := n
		fns = append(fns, func() { p.pass(n) })
	}
	release(fns)
}

// Answer pressed here on a held call: meowcaller now gets the offer (it decrypts the call key, preaccepts and
// reports the call, which track() picks up) and the relay stanzas that came meanwhile. Answers the call, or
// nil with why not.
func (e *callEngine) unhold(id string) (*liveCall, error) {
	e.mu.Lock()
	p := e.pending[id]
	e.mu.Unlock()
	if p == nil {
		return nil, nil
	}
	// Refused while it goes on ringing: the phone can still take it.
	if _, group, _ := signaling.ParseGroupInviteSnapshot(p.offer.Data); group || !p.offer.GroupJID.IsEmpty() {
		return nil, errors.New("group calls are not built yet: answer on the phone")
	}
	if signaling.OfferHasVideo(p.offer.Data) {
		return nil, errors.New("video calls are not built yet: answer on the phone")
	}
	if p = e.takePending(id); p == nil {
		return nil, nil // ended this very moment
	}
	e.toMeowcaller(p.offer)
	lc := e.get(id)
	if lc == nil {
		if e.askKeyAgain(p.offer) {
			e.pendingEnded(id, p, "its key could not be read")
			return nil, errorf("the key of call %q could not be read and was asked for again: answer when it rings anew, or on the phone", id)
		}
		e.pendingEnded(id, p, "the call could not be taken up here")
		return nil, errorf("call %q could not be taken up here (its key did not open); answer on the phone", id)
	}
	for _, evt := range p.held {
		e.toMeowcaller(evt)
	}
	if len(p.nodes) > 0 {
		e.mu.Lock()
		for _, n := range p.nodes {
			n := n
			lc.held = append(lc.held, func() { p.pass(n) })
		}
		e.mu.Unlock()
	}
	return lc, nil
}

// The person declines here a call that rings here. Their decision, so the call ends for every device.
func (e *callEngine) declinePending(id string) error {
	p := e.takePending(id)
	if p == nil {
		return errorf("no call %q rings here", id)
	}
	to := p.offer.CallCreator
	if to.IsEmpty() {
		to = p.offer.From
	}
	err := sendReject(e.cli, to, id)
	logf("calls: %s declined here (sent <reject>, err=%v)", id, err)
	e.pendingEnded(id, p, "declined here")
	return err
}

// The reject as WhatsApp's own apps send it: to the very device that calls. whatsmeow's RejectCall leaves the device
// out, so the no reached only the caller's phone, and a caller on a linked device heard it ring on.
func rejectNode(caller types.JID, callID, id string) waBinary.Node {
	n := signaling.BuildReject(callID, caller, caller)
	n.Attrs["id"] = id
	n.Content.([]waBinary.Node)[0].Attrs["count"] = "0"
	return n
}

func sendReject(cli *whatsmeow.Client, caller types.JID, callID string) error {
	return cli.DangerousInternals().SendNode(context.Background(), rejectNode(caller, callID, cli.GenerateMessageID()))
}

// A call placed here that rings with no answer for placedRingLimit is hung up.
func (e *callEngine) limitRinging(lc *liveCall) {
	time.AfterFunc(placedRingLimit, func() {
		if lc.done.Load() || lc.peerAccepted.Load() {
			return
		}
		logf("calls: %s rang %s with no answer; hanging up", lc.call.ID(), placedRingLimit)
		e.ended(lc, "no answer")
		e.hangUp(lc)
	})
}

// The relay endpoints a call stanza carries, for the log: name, and the marks meowcaller picks by (fna: the
// caller's uplink relay, which a callee must use; auth: an outbound token). Infrastructure only.
func relaySummary(n *waBinary.Node) string {
	r := findRelayNode(n)
	if r == nil {
		return "none"
	}
	var parts []string
	for _, k := range r.GetChildren() {
		if k.Tag != "te2" {
			continue
		}
		ag := k.Attrs
		s := attrText(ag["relay_name"])
		if v, _ := ag["is_fna"].(string); v == "1" {
			s += "(fna)"
		}
		if v, ok := ag["auth_token_id"]; ok && attrText(v) != "0" {
			s += "(auth)"
		}
		if b, ok := k.Content.([]byte); ok && len(b) != 6 {
			s += "(v6)"
		}
		parts = append(parts, s)
	}
	if peer := attrText(r.Attrs["peer_pid"]); peer != "?" {
		parts = append(parts, "peer_pid="+peer)
	}
	return strings.Join(parts, " ")
}

func findRelayNode(n *waBinary.Node) *waBinary.Node {
	if n == nil {
		return nil
	}
	if n.Tag == "relay" {
		return n
	}
	kids := n.GetChildren()
	for i := range kids {
		if r := findRelayNode(&kids[i]); r != nil {
			return r
		}
	}
	return nil
}

// The shape of a call stanza for the log: who sent it, the child's attributes and the tags under it. Never
// content, never the sender's push name, never a phone number (an @s.whatsapp.net value is written <pn>).
func stanzaShape(node *waBinary.Node) string {
	var b strings.Builder
	ag := node.Attrs
	for _, k := range []string{"from", "platform", "version"} {
		if v, ok := ag[k]; ok {
			b.WriteString(" " + k + "=" + attrText(v))
		}
	}
	kids := node.GetChildren()
	if len(kids) == 0 {
		return strings.TrimSpace(b.String())
	}
	kid := kids[0]
	b.WriteString(" | " + kid.Tag)
	keys := make([]string, 0, len(kid.Attrs))
	for k := range kid.Attrs {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	for _, k := range keys {
		b.WriteString(" " + k + "=" + attrText(kid.Attrs[k]))
	}
	if gk := kid.GetChildren(); len(gk) > 0 {
		tags := make([]string, 0, len(gk))
		for _, g := range gk {
			if len(tags) < 12 {
				tags = append(tags, g.Tag)
			}
		}
		b.WriteString(" [" + strings.Join(tags, ",") + "]")
	}
	return strings.TrimSpace(b.String())
}

func attrText(v any) string {
	var s string
	switch x := v.(type) {
	case types.JID:
		if x.Server == types.DefaultUserServer {
			return "<pn>"
		}
		s = x.String()
	case string:
		s = x
	default:
		s = "?"
		if x != nil {
			s = reflect.TypeOf(x).String()
		}
	}
	if strings.Contains(s, "@"+types.DefaultUserServer) {
		return "<pn>"
	}
	if len(s) > 48 {
		s = s[:48] + "…"
	}
	return s
}
