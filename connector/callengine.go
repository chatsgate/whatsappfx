package main

import (
	"os"
	"reflect"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"github.com/purpshell/meowcaller"
	"github.com/rs/zerolog"
	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/types"
)

/*
Voice calls, through meowcaller (github.com/purpshell/meowcaller, MIT), pinned at commit 27a3c6b, the last
commit on upstream go.mau.fi/whatsmeow before the library moved to a renamed fork, with its later sound fixes copied
in (./meowcaller, see PATCHES.md there). It attaches to the same
*whatsmeow.Client as everything else here and brings the media stack: call keys, relay, SRTP and WhatsApp's
MLOW codec, all in Go, so the build stays CGO_ENABLED=0.

Off unless the connector is started with --calls=live (or WHATSAPPFX_CALLS=live); the app starts it so unless its
settings say calls = "off". Left to itself meowcaller
sends a <preaccept> for every incoming offer; it does not get the offer until the person answers here
(callengine_hold.go), so a call that only rings here sends nothing. Messaging does not depend on any of this:
when the engine is off, or its hooks did not install, the call verbs answer an error and nothing else changes.

The connector never touches a sound device. Audio goes to and from the daemon over a per-call loopback
socket (callengine_audio.go); the daemon owns the microphone, the speaker, mute and the transcription tap.
*/

// The whatsmeow version the hook was checked against. callengine_test.go fails when go.mod moves away from
// it, so a whatsmeow upgrade cannot reach a release without the hook being looked at again.
const hookVerifiedWhatsmeow = "v0.0.0-20261202155347-f9f3b1a41006"

// A call that was answered or placed but never got media is hung up after this long, so a relay that
// never answers does not leave the window on "Connecting" for good.
const connectingLimit = 45 * time.Second

// A call that was active and then hears nothing from the other side for this long is over, whatever the
// signalling said or failed to say: the other side's media has stopped (seen live: its device ended the call
// and the ending never reached us). Not counted while the other side says it is muted. Variables for the tests.
var (
	silenceLimit = 20 * time.Second
	silenceTick  = time.Second
)

func callsWanted(flagValue string) bool {
	v := flagValue
	if v == "" {
		v = os.Getenv("WHATSAPPFX_CALLS")
	}
	return strings.EqualFold(strings.TrimSpace(v), "live")
}

type callEngine struct {
	mc     *meowcaller.Client
	cli    *whatsmeow.Client
	broken string // why calls cannot work on this client; "" when the hook is in

	mu      sync.Mutex
	calls   map[string]*liveCall
	placed  sync.Map                                  // call id -> chat, of the calls placed here
	pending map[string]*pendingCall                   // incoming calls ringing here, kept from meowcaller until answered here
	over    sync.Map                                  // call id -> why (the reason of a <terminate>), of the calls placed here that are over
	offers  sync.Map                                  // call id -> types.BasicCallMeta of an incoming offer: where our accept and mute_v2 go
	inner   []whatsmeow.EventHandlerWithSuccessStatus // meowcaller's own event handlers, behind the screen
}

type liveCall struct {
	call  *meowcaller.Call
	chat  string
	out   bool
	audio *audioBridge
	muted atomic.Bool
	taken atomic.Bool // answered here, or placed here
	done  atomic.Bool
	timer atomic.Pointer[time.Timer]

	peerAccepted atomic.Bool // placed here: the other side picked up
	ringing      atomic.Bool // placed here: a device of the other side rings
	flowing      atomic.Bool // the other side's audio reaches us
	peerMuted    atomic.Bool // the other side said (mute_v2) its microphone is off
	peerDevice   atomic.Pointer[types.JID]
	peerDevices  atomic.Pointer[[]types.JID] // placed here: every device of the callee the offer went to
	othersTold   atomic.Bool                 // placed here: the callee's other devices were told it was picked up

	// under callEngine.mu
	answered     bool     // meowcaller's Answer has run
	held         []func() // the caller's mute_v2 stanzas that came while it rang, for after the answer
	muteSeen     bool     // answered here: a mute_v2 reached meowcaller after the answer, so it sends the accept
	selfAccepted bool     // answered here: no mute_v2 came, our own accept went
	last         string   // the state last told to the daemon
}

// Must run before the client connects: meowcaller installs its hook into whatsmeow's handler table then.
func newCallEngine(c *whatsmeow.Client) *callEngine {
	log := zerolog.New(zerolog.ConsoleWriter{Out: os.Stderr, NoColor: true, TimeFormat: "15:04:05"}).
		Level(zerolog.InfoLevel).With().Timestamp().Str("part", "calls").Logger()
	e := &callEngine{calls: map[string]*liveCall{}, pending: map[string]*pendingCall{}, cli: c}
	before := eventHandlerCount(c)
	e.mc = meowcaller.NewClient(c, meowcaller.WithLogger(log))
	if !callHookInstalled(c) {
		e.broken = "the call hook did not install on this whatsmeow (its handler table changed); calls are unavailable"
		logf("calls: %s", e.broken)
	} else if err := e.wrapCallNodes(c); err != nil {
		e.broken = "the call stanza hook did not install: " + err.Error()
		logf("calls: %s", e.broken)
	} else if err := e.screenEvents(c, before); err != nil || before < 0 {
		// Without the screen meowcaller would preaccept every call that rings: no calls rather than that.
		e.broken = "the call event screen did not install"
		if err != nil {
			e.broken += ": " + err.Error()
		}
		logf("calls: %s", e.broken)
	} else if err := e.wrapAckNodes(c); err != nil {
		logf("calls: the relay log of placed calls did not install (calls work without it): %v", err) // diagnostics only
	}
	e.mc.OnIncomingCall(func(call *meowcaller.Call) {
		e.track(&liveCall{call: call, chat: call.Peer().ToNonAD().String()})
	})
	return e
}

// Every new client gets its own engine (newClient is also the relogin path); the calls of the one it
// replaces cannot go on without it.
func (s *session) attachCalls(c *whatsmeow.Client) {
	var next *callEngine
	if s.callsOn {
		next = newCallEngine(c)
	}
	if prev := s.calls.Swap(next); prev != nil {
		prev.abortAll("the link to WhatsApp was reset")
	}
}

// whatsmeow has no handler of its own for <ack>; meowcaller adds one, and that is the only way one gets
// there. Its presence proves the hook went in on this very client.
func callHookInstalled(c *whatsmeow.Client) bool {
	field := reflect.ValueOf(c).Elem().FieldByName("nodeHandlers")
	if !field.IsValid() || field.Kind() != reflect.Map || field.Type().Key().Kind() != reflect.String {
		return false
	}
	ack := field.MapIndex(reflect.ValueOf("ack"))
	call := field.MapIndex(reflect.ValueOf("call"))
	return ack.IsValid() && !ack.IsNil() && call.IsValid() && !call.IsNil()
}

func (e *callEngine) state() string {
	if e.broken != "" {
		return "unavailable: " + e.broken
	}
	return "live"
}

func (e *callEngine) track(lc *liveCall) {
	id := lc.call.ID()
	e.mu.Lock()
	e.calls[id] = lc
	e.mu.Unlock()
	lc.call.OnStateChange(func(p meowcaller.CallPhase) {
		if p != meowcaller.CallPhaseEnded { // OnEnd follows with the reason
			e.refresh(lc, nil)
		}
	})
	lc.call.OnEnd(func(reason string) { e.ended(lc, endWords(reason)) })
	lc.call.OnMuteState(func(muted bool) { e.peerMute(lc, muted) })
	if lc.call.State() == meowcaller.CallPhaseEnded {
		e.ended(lc, "ended") // before the listeners were in: OnEnd will not come again
		return
	}
	e.refresh(lc, nil)
}

// The state the daemon is told. meowcaller's own phase runs ahead of what a person means by it: it
// starts media, and so says "connecting" (or "active" on early media), before the other side has
// picked up, and its Answer moves an early "active" back to "connecting" for good. So a call placed
// here rings until the other side accepts, one answered here connects until the other side's audio
// reaches us, and then it is active.
func (e *callEngine) stateOf(lc *liveCall) string {
	switch {
	case lc.done.Load():
		return "ended"
	case lc.out && !lc.peerAccepted.Load():
		if lc.ringing.Load() {
			return "ringing"
		}
		return "calling"
	case !lc.out && !lc.taken.Load():
		return "ringing"
	case lc.flowing.Load():
		return "active"
	default:
		return "connecting"
	}
}

// Tells the daemon when the state changed, or always when extra carries news (the peer's mute).
func (e *callEngine) refresh(lc *liveCall, extra map[string]any) {
	st := e.stateOf(lc)
	if st == "ended" {
		return // ended() tells it, with the reason
	}
	e.mu.Lock()
	changed := st != lc.last
	lc.last = st
	e.mu.Unlock()
	if changed {
		logf("calls: %s %s (%s)", lc.call.ID(), st, direction(lc))
		switch st {
		case "connecting":
			e.watch(lc)
		case "active":
			e.watchSilence(lc)
			e.reportSound(lc)
		}
	}
	if changed || extra != nil {
		emit("callstate", e.payload(lc, st, "", extra))
	}
}

// A call that was answered or picked up but whose audio never arrives is hung up, so a relay that
// never answers does not leave the window on "Connecting" for good.
func (e *callEngine) watch(lc *liveCall) {
	t := time.AfterFunc(connectingLimit, func() {
		if !lc.flowing.Load() && !lc.done.Load() {
			logf("calls: %s never got media; hanging up", lc.call.ID())
			e.ended(lc, "no audio connection")
			e.hangUp(lc)
		}
	})
	if !lc.timer.CompareAndSwap(nil, t) {
		t.Stop()
	}
}

// An active call whose other side goes quiet for silenceLimit (and has not said it is muted) is ended
// here and hung up, which also tells the other side, should it still be there.
func (e *callEngine) watchSilence(lc *liveCall) {
	b := lc.audio
	if b == nil {
		return
	}
	b.heardNow()
	go func() {
		t := time.NewTicker(silenceTick)
		defer t.Stop()
		for {
			select {
			case <-b.done:
				return
			case <-t.C:
			}
			if lc.done.Load() {
				return
			}
			if lc.peerMuted.Load() {
				b.heardNow() // the quiet of a muted microphone is not an ended call
				continue
			}
			if quiet := b.quietFor(); quiet >= silenceLimit {
				logf("calls: %s no audio from the other side for %s; hanging up", lc.call.ID(), quiet.Round(time.Second))
				e.ended(lc, "no audio from the other side for "+silenceLimit.String())
				e.hangUp(lc)
				return
			}
		}
	}()
}

// The other side's mute_v2: remembered for the silence watch, and told to the daemon.
func (e *callEngine) peerMute(lc *liveCall, muted bool) {
	if lc.peerMuted.Swap(muted) != muted && lc.audio != nil {
		lc.audio.heardNow()
	}
	e.refresh(lc, map[string]any{"peerMuted": muted})
}

// Sends meowcaller's terminate (it also tears down the media). No engine in the unit tests.
// A call placed here and not yet picked up is ended on every device of the callee first (callengine_ring.go):
// meowcaller's own terminate goes to the person and reaches none of the devices that ring.
func (e *callEngine) hangUp(lc *liveCall) {
	if e.mc != nil {
		if lc.out && !lc.peerAccepted.Load() {
			e.endOnDevices(lc, "", types.EmptyJID)
		}
		_ = lc.call.Hangup()
	}
}

func direction(lc *liveCall) string {
	if lc.out {
		return "out"
	}
	return "in"
}

// Once per call, whichever comes first: meowcaller's OnEnd, our own watchdog, or a reset of the client.
func (e *callEngine) ended(lc *liveCall, reason string) {
	if !lc.done.CompareAndSwap(false, true) {
		return
	}
	id := lc.call.ID()
	why := ""
	if lc.peerAccepted.Load() || lc.peerDevice.Load() != nil {
		why = "accepted_elsewhere"
	} else if strings.Contains(reason, "reject") {
		why = "rejected_elsewhere"
	}
	if _, group := lc.call.GroupState(); lc.out && !group {
		e.over.Store(id, why) // before the call is forgotten: a device can begin to ring for it later (stopLate)
	}
	e.mu.Lock()
	if e.calls[id] == lc {
		delete(e.calls, id)
	}
	held := lc.held
	lc.held = nil
	e.mu.Unlock()
	e.offers.Delete(id)
	release(held) // so whatsmeow acks them; meowcaller no longer knows the call
	if t := lc.timer.Load(); t != nil {
		t.Stop()
	}
	if lc.audio != nil {
		lc.audio.close()
	}
	// Placed here and ended before anyone picked up (a decline on the phone, the phone's own ring timeout, our
	// limit): the callee's devices still ringing are told, or they ring on for minutes (callengine_ring.go).
	if lc.out && !lc.peerAccepted.Load() && lc.call != nil && e.mc != nil {
		go e.endOnDevices(lc, why, types.EmptyJID)
	}
	logf("calls: %s ended (%s): %s", id, direction(lc), reason)
	if lc.out {
		e.placedRow(lc, "terminate", reason)
	}
	emit("callstate", e.payload(lc, "ended", reason, nil))
}

func (e *callEngine) get(callID string) *liveCall {
	e.mu.Lock()
	defer e.mu.Unlock()
	return e.calls[callID]
}

// The client under this engine is being thrown away (a logout, a re-pair): its calls cannot go on.
func (e *callEngine) abortAll(reason string) {
	e.mu.Lock()
	all := make([]*liveCall, 0, len(e.calls))
	for _, lc := range e.calls {
		all = append(all, lc)
	}
	held := make([]string, 0, len(e.pending))
	for id := range e.pending {
		held = append(held, id)
	}
	e.mu.Unlock()
	for _, id := range held {
		e.endPending(id, reason)
	}
	for _, lc := range all {
		e.ended(lc, reason)
		_ = lc.call.Hangup()
	}
}

func (e *callEngine) payload(lc *liveCall, state, reason string, extra map[string]any) map[string]any {
	p := map[string]any{"callId": lc.call.ID(), "chat": lc.chat, "direction": direction(lc), "state": state,
		"taken": lc.taken.Load(), "video": false}
	if reason != "" {
		p["reason"] = reason
	}
	for k, v := range extra {
		p[k] = v
	}
	return p
}
