package main

import (
	"bufio"
	"context"
	"encoding/binary"
	"io"
	"net"
	"os"
	"reflect"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"
	"unsafe"

	"github.com/purpshell/meowcaller"
	"go.mau.fi/whatsmeow"
	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/store"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
	waLog "go.mau.fi/whatsmeow/util/log"
)

// The guard. meowcaller reaches into whatsmeow's unexported handler table by reflection; these fail the
// build (release.ps1 runs them) when a whatsmeow change would quietly turn calls off.

func TestCallHookWhatsmeowIsTheVerifiedOne(t *testing.T) {
	f, err := os.Open("go.mod")
	if err != nil {
		t.Fatal(err)
	}
	defer f.Close()
	sc := bufio.NewScanner(f)
	for sc.Scan() {
		fields := strings.Fields(sc.Text())
		if len(fields) >= 2 && fields[0] == "go.mau.fi/whatsmeow" {
			if fields[1] != hookVerifiedWhatsmeow {
				t.Fatalf("whatsmeow moved from %s to %s: check meowcaller's hook against it (its engine_hook_test and this file), then update hookVerifiedWhatsmeow", hookVerifiedWhatsmeow, fields[1])
			}
			return
		}
	}
	t.Fatal("go.mod has no go.mau.fi/whatsmeow requirement")
}

func TestCallHookTableHasTheShapeMeowcallerExpects(t *testing.T) {
	c := whatsmeow.NewClient(&store.Device{}, waLog.Noop)
	field := reflect.ValueOf(c).Elem().FieldByName("nodeHandlers")
	if !field.IsValid() {
		t.Fatal("whatsmeow.Client has no nodeHandlers field any more")
	}
	want := reflect.TypeOf(map[string]func(context.Context, *waBinary.Node){})
	got := field.Type()
	if got.Kind() != reflect.Map || got.Key() != want.Key() || got.Elem().Kind() != reflect.Func ||
		got.Elem().NumIn() != 2 || got.Elem().In(0) != want.Elem().In(0) || got.Elem().In(1) != want.Elem().In(1) ||
		got.Elem().NumOut() != 0 {
		t.Fatalf("nodeHandlers is %v now, meowcaller expects %v", got, want)
	}
	if v := field.MapIndex(reflect.ValueOf("call")); !v.IsValid() || v.IsNil() {
		t.Fatal("whatsmeow no longer handles <call> through nodeHandlers")
	}
	if v := field.MapIndex(reflect.ValueOf("ack")); v.IsValid() {
		t.Fatal("whatsmeow handles <ack> itself now: meowcaller's ack hook would replace it, check what it does first")
	}
	if callHookInstalled(c) {
		t.Fatal("hook reported installed on a client nobody attached to")
	}
}

func TestCallHookInstallsOnOurClient(t *testing.T) {
	c := whatsmeow.NewClient(&store.Device{}, waLog.Noop)
	e := newCallEngine(c)
	if e.broken != "" || !callHookInstalled(c) {
		t.Fatalf("hook not installed: %q", e.broken)
	}
	if e.state() != "live" {
		t.Fatalf("state %q", e.state())
	}
}

func TestCallsAreOffUnlessAskedFor(t *testing.T) {
	t.Setenv("WHATSAPPFX_CALLS", "")
	if callsWanted("") || callsWanted("off") || callsWanted("stub") {
		t.Fatal("calls on without --calls=live")
	}
	if !callsWanted("live") || !callsWanted(" LIVE ") {
		t.Fatal("--calls=live not honoured")
	}
	t.Setenv("WHATSAPPFX_CALLS", "live")
	if !callsWanted("") {
		t.Fatal("WHATSAPPFX_CALLS=live not honoured")
	}
	s := &session{}
	s.attachCalls(whatsmeow.NewClient(&store.Device{}, waLog.Noop))
	if s.calls.Load() != nil {
		t.Fatal("an engine was attached with calls off")
	}
	if _, err := s.engine(); err == nil {
		t.Fatal("call verbs accepted with calls off")
	}
}

// The audio socket, end to end on loopback, playing the daemon's part. No account, no sound device.

func dialBridge(t *testing.T, b *audioBridge, token string) net.Conn {
	t.Helper()
	c, err := net.Dial("tcp", "127.0.0.1:"+strconv.Itoa(b.port()))
	if err != nil {
		t.Fatal(err)
	}
	if _, err := c.Write([]byte(token + "\n")); err != nil {
		t.Fatal(err)
	}
	return c
}

func frameOf(v int16) []byte {
	out := make([]byte, frameBytes)
	for i := 0; i < meowcaller.FrameSamples; i++ {
		binary.LittleEndian.PutUint16(out[2*i:], uint16(v))
	}
	return out
}

func waitFrame(t *testing.T, src micSource) []float32 {
	t.Helper()
	deadline := time.Now().Add(2 * time.Second)
	for time.Now().Before(deadline) {
		if f, err := src.ReadFrame(); err != nil {
			t.Fatal(err)
		} else if f != nil {
			return f
		}
		time.Sleep(5 * time.Millisecond)
	}
	t.Fatal("no microphone frame arrived")
	return nil
}

func TestAudioBridgeRefusesAWrongTokenThenServesTheRightOne(t *testing.T) {
	var muted atomic.Bool
	heard := make(chan struct{}, 2)
	b, err := newAudioBridge(&muted, func() { heard <- struct{}{} })
	if err != nil {
		t.Fatal(err)
	}
	defer b.close()
	src := micSource{b}
	if f, err := src.ReadFrame(); f != nil || err != nil {
		t.Fatal("an empty queue must read as silence, at once")
	}

	bad := dialBridge(t, b, strings.Repeat("0", len(b.token)))
	_ = bad.SetReadDeadline(time.Now().Add(2 * time.Second))
	if _, err := bad.Read(make([]byte, 1)); err == nil {
		t.Fatal("a wrong token was let in")
	}
	bad.Close()

	c := dialBridge(t, b, b.token)
	defer c.Close()
	if _, err := c.Write(frameOf(16384)); err != nil {
		t.Fatal(err)
	}
	time.Sleep(50 * time.Millisecond)
	if f, _ := src.ReadFrame(); f != nil || b.silences.Load() != 0 {
		t.Fatal("the first microphone frame went out with nothing behind it, or the wait for more was counted as a fault")
	}
	if _, err := c.Write(frameOf(16384)); err != nil {
		t.Fatal(err)
	}
	f := waitFrame(t, src)
	if len(f) != meowcaller.FrameSamples || f[0] != 0.5 || f[len(f)-1] != 0.5 {
		t.Fatalf("microphone frame came through as %d samples, first %v", len(f), f[0])
	}

	muted.Store(true)
	if _, err := c.Write(frameOf(16384)); err != nil {
		t.Fatal(err)
	}
	time.Sleep(100 * time.Millisecond)
	if f, _ := src.ReadFrame(); f != nil {
		t.Fatal("a muted call sent the microphone")
	}
	muted.Store(false)

	// the other side, in uneven pieces, must reach the daemon as whole 960-sample frames
	sink := remoteSink{b}
	piece := func(n int, v float32) []float32 {
		p := make([]float32, n)
		for i := range p {
			p[i] = v
		}
		return p
	}
	_ = sink.WriteFrame(piece(700, 0.25))
	_ = sink.WriteFrame(piece(700, 0.25))
	_ = sink.WriteFrame(piece(520, -0.25))
	_ = c.SetReadDeadline(time.Now().Add(2 * time.Second))
	got := make([]byte, 2*frameBytes)
	if _, err := io.ReadFull(c, got); err != nil {
		t.Fatal(err)
	}
	first := int16(binary.LittleEndian.Uint16(got[0:]))
	last := int16(binary.LittleEndian.Uint16(got[len(got)-2:]))
	if first != 8192 || last != -8192 {
		t.Fatalf("remote frames came through as %d .. %d", first, last)
	}
	select {
	case <-heard:
	case <-time.After(2 * time.Second):
		t.Fatal("the first frame of the other side was not reported")
	}
	if len(heard) != 0 {
		t.Fatal("the other side's audio was reported more than once")
	}

	_ = sink.Close()
	_ = c.SetReadDeadline(time.Now().Add(2 * time.Second))
	if _, err := c.Read(make([]byte, 1)); err == nil {
		t.Fatal("the socket stayed open after the call ended")
	}
}

func TestOfferDropsTheOldestWhenFull(t *testing.T) {
	q := make(chan int, 2)
	offer(q, 1)
	offer(q, 2)
	offer(q, 3)
	if a, b := <-q, <-q; a != 2 || b != 3 {
		t.Fatalf("queue kept %d, %d", a, b)
	}
}

func TestAnOfferThatSaysTheCallEndedIsNotARing(t *testing.T) {
	ended := &waBinary.Node{Tag: "offer", Attrs: waBinary.Attrs{"is_call_ended": "1", "terminate_reason": "accepted_elsewhere"}}
	if ok, why := offerEnded(ended); !ok || why != "accepted_elsewhere" {
		t.Fatalf("ended offer read as %v %q", ok, why)
	}
	if ok, _ := offerEnded(&waBinary.Node{Tag: "offer", Attrs: waBinary.Attrs{"call-id": "X"}}); ok {
		t.Fatal("a real offer read as ended")
	}
	if ok, _ := offerEnded(nil); ok {
		t.Fatal("no node read as ended")
	}
}

// A caller's mute_v2 that arrives while the call rings here must reach meowcaller only after its Answer,
// or meowcaller never sends the accept; and every held stanza is handed on in the end, so it is acked.
func TestMuteWhileRingingIsHeldUntilAnswered(t *testing.T) {
	ringing := &liveCall{call: &meowcaller.Call{}}
	ended := &liveCall{call: &meowcaller.Call{}}
	placed := &liveCall{call: &meowcaller.Call{}, out: true}
	e := &callEngine{calls: map[string]*liveCall{"R": ringing, "E": ended, "P": placed}}
	var handled atomic.Int32
	pass := func(*waBinary.Node) { handled.Add(1) }
	other := &waBinary.Node{Tag: "call", Content: []waBinary.Node{{Tag: "relaylatency", Attrs: waBinary.Attrs{"call-id": "R"}}}}

	if e.onCallNode(muteNode("R"), pass) != nil || e.onCallNode(muteNode("E"), pass) != nil {
		t.Fatal("a ringing call's mute_v2 went through")
	}
	for _, n := range []*waBinary.Node{other, muteNode("P"), muteNode("unknown")} {
		if e.onCallNode(n, pass) != n {
			t.Fatal("held or changed something other than a ringing call's mute_v2")
		}
	}
	e.answered(ringing)
	waitCount(t, &handled, 1)
	if !ringing.muteSeen {
		t.Fatal("the released mute_v2 was not counted as seen, so our own accept would follow meowcaller's")
	}
	if n := muteNode("R"); e.onCallNode(n, pass) != n {
		t.Fatal("held or changed a mute_v2 of a call meowcaller accepts")
	}
	e.ended(ended, "test")
	waitCount(t, &handled, 2)
}

// Once our own accept went (the caller sent no mute_v2), meowcaller must not see a later mute_v2 as the
// cue for a second accept: it gets the stanza without its call id, and the call is left alone.
func TestAfterOurOwnAcceptAMuteCannotTriggerASecondOne(t *testing.T) {
	lc := &liveCall{call: &meowcaller.Call{}, answered: true, selfAccepted: true}
	lc.taken.Store(true)
	e := &callEngine{calls: map[string]*liveCall{"A": lc}}
	n := muteNode("A")
	got := e.onCallNode(n, func(*waBinary.Node) { t.Fatal("held") })
	if got == nil || got == n {
		t.Fatal("handed on unchanged")
	}
	if _, has := got.GetChildren()[0].Attrs["call-id"]; has {
		t.Fatal("meowcaller would still see the call id")
	}
	if n.GetChildren()[0].Attrs["call-id"] != "A" || got.GetChildren()[0].Attrs["mute-state"] != "0" {
		t.Fatal("the original stanza was changed, or the copy lost its other attributes")
	}
}

// The live failure of 2026-12-06, through the real chain (our wrapper, meowcaller's raw hook, whatsmeow's
// parser) on an offline client: the callee's OTHER linked device sent a <terminate> 26 s into a call that its
// first device had accepted, and meowcaller, which goes by the call id of the event it is handed, ended the
// caller's side; the device in the call was never told. A terminate or reject from a device not in a
// picked-up call must reach the event handlers without its call id; one from the device in the call, or for
// a call still ringing, must reach them as it came.
func TestAStrayDevicesEndDoesNotEndTheCall(t *testing.T) {
	c := whatsmeow.NewClient(&store.Device{}, waLog.Noop)
	e := newCallEngine(c)
	if e.broken != "" {
		t.Fatal(e.broken)
	}
	var mu sync.Mutex
	var seen []string // what meowcaller's handler (registered first) and ours were given, by call id
	c.AddEventHandler(func(evt any) {
		mu.Lock()
		defer mu.Unlock()
		switch ev := evt.(type) {
		case *events.CallTerminate:
			seen = append(seen, "terminate:"+ev.CallID)
		case *events.CallReject:
			seen = append(seen, "reject:"+ev.CallID)
		}
	})
	deliver := func(tag, id string, from, creator types.JID) string {
		t.Helper()
		mu.Lock()
		seen = nil
		mu.Unlock()
		n := &waBinary.Node{Tag: "call", Attrs: waBinary.Attrs{"id": "S" + tag, "from": from, "t": "1796581172"},
			Content: []waBinary.Node{{Tag: tag, Attrs: waBinary.Attrs{"call-id": id, "call-creator": creator}}}}
		callNodeHandler(t, c)(context.Background(), n)
		mu.Lock()
		defer mu.Unlock()
		if len(seen) != 1 {
			t.Fatalf("%s from %s: events %v", tag, from, seen)
		}
		return seen[0]
	}
	lid := func(user string, device uint16) types.JID {
		return types.JID{User: user, Device: device, Server: types.HiddenUserServer}
	}
	us, inCall, otherOfTheirs, ourOther := lid("111", 1), lid("222", 36), lid("222", 35), lid("111", 0)

	// placed here, picked up by the callee's device 36
	placed := &liveCall{call: &meowcaller.Call{}, out: true}
	placed.taken.Store(true)
	placed.peerAccepted.Store(true)
	placed.peerDevice.Store(&inCall)
	// answered here, rung by the caller's device 36
	answered := &liveCall{call: &meowcaller.Call{}}
	answered.taken.Store(true)
	e.offers.Store("IN", types.BasicCallMeta{CallID: "IN", From: inCall, CallCreator: inCall})
	// placed here, still ringing: no device is in it yet
	ringing := &liveCall{call: &meowcaller.Call{}, out: true}
	ringing.taken.Store(true)
	e.mu.Lock()
	e.calls["OUT"], e.calls["IN"], e.calls["RING"] = placed, answered, ringing
	e.mu.Unlock()

	if got := deliver("terminate", "OUT", otherOfTheirs, us); got != "terminate:" {
		t.Fatalf("the other side's second device ended the call: meowcaller was handed %q", got)
	}
	if got := deliver("reject", "OUT", otherOfTheirs, us); got != "reject:" {
		t.Fatalf("a late decline from the other side's second device reached meowcaller as %q", got)
	}
	if got := deliver("reject", "IN", ourOther, inCall); got != "reject:" {
		t.Fatalf("our own number's other device ended a call answered here: %q", got)
	}
	if got := deliver("terminate", "OUT", inCall, us); got != "terminate:OUT" {
		t.Fatalf("the hang-up of the device in the call was lost: %q", got)
	}
	if got := deliver("terminate", "IN", inCall, inCall); got != "terminate:IN" {
		t.Fatalf("the caller's hang-up was lost: %q", got)
	}
	if got := deliver("terminate", "RING", otherOfTheirs, us); got != "terminate:RING" {
		t.Fatalf("a ringing call's terminate was changed: %q", got)
	}
	if got := deliver("terminate", "OUT", types.JID{User: "222", Device: 35, Server: types.DefaultUserServer}, us); got != "terminate:OUT" {
		t.Fatalf("a sender in another kind of address (not comparable) was judged stray: %q", got)
	}
}

func callNodeHandler(t *testing.T, c *whatsmeow.Client) func(context.Context, *waBinary.Node) {
	t.Helper()
	field := reflect.ValueOf(c).Elem().FieldByName("nodeHandlers")
	handlers := reflect.NewAt(field.Type(), unsafe.Pointer(field.UnsafeAddr())).Elem()
	h := handlers.MapIndex(reflect.ValueOf("call"))
	return func(ctx context.Context, n *waBinary.Node) {
		h.Call([]reflect.Value{reflect.ValueOf(ctx), reflect.ValueOf(n)})
	}
}

// The other side's media stops and no ending reaches us: the call is ended and hung up after silenceLimit,
// but not while audio arrives, and not while the other side says it is muted.
func TestAnActiveCallThatGoesQuietIsEnded(t *testing.T) {
	limit, tick := silenceLimit, silenceTick
	silenceLimit, silenceTick = 300*time.Millisecond, 10*time.Millisecond
	defer func() { silenceLimit, silenceTick = limit, tick }()

	var muted atomic.Bool
	b, err := newAudioBridge(&muted, nil)
	if err != nil {
		t.Fatal(err)
	}
	defer b.close()
	lc := &liveCall{call: &meowcaller.Call{}, out: true, audio: b}
	lc.taken.Store(true)
	lc.peerAccepted.Store(true)
	lc.flowing.Store(true)
	e := &callEngine{calls: map[string]*liveCall{"Q": lc}}
	sink := remoteSink{b}
	frame := make([]float32, meowcaller.FrameSamples)

	e.refresh(lc, nil) // active: the watch starts
	for end := time.Now().Add(3 * silenceLimit); time.Now().Before(end); time.Sleep(20 * time.Millisecond) {
		_ = sink.WriteFrame(frame)
	}
	if lc.done.Load() {
		t.Fatal("ended while the other side's audio arrived")
	}
	e.peerMute(lc, true)
	time.Sleep(3 * silenceLimit)
	if lc.done.Load() {
		t.Fatal("the quiet of a muted microphone ended the call")
	}
	e.peerMute(lc, false)
	quietFrom := time.Now()
	for deadline := quietFrom.Add(10 * silenceLimit); !lc.done.Load() && time.Now().Before(deadline); {
		time.Sleep(5 * time.Millisecond)
	}
	if !lc.done.Load() {
		t.Fatal("a call that heard nothing went on")
	}
	if took := time.Since(quietFrom); took < silenceLimit {
		t.Fatalf("ended after %s of quiet, before the limit of %s", took, silenceLimit)
	}
	select {
	case <-b.done:
	default:
		t.Fatal("the audio socket stayed open after the call ended")
	}
}

func muteNode(id string) *waBinary.Node {
	return &waBinary.Node{Tag: "call", Attrs: waBinary.Attrs{"id": "S1", "from": "x@lid"},
		Content: []waBinary.Node{{Tag: "mute_v2", Attrs: waBinary.Attrs{"call-id": id, "mute-state": "0"}}}}
}

func waitCount(t *testing.T, n *atomic.Int32, want int32) {
	t.Helper()
	for deadline := time.Now().Add(2 * time.Second); time.Now().Before(deadline); time.Sleep(5 * time.Millisecond) {
		if n.Load() == want {
			return
		}
	}
	t.Fatalf("handled %d stanzas, want %d", n.Load(), want)
}
