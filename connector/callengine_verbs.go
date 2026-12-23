package main

import (
	"context"
	"encoding/json"
	"errors"
	"time"

	"github.com/purpshell/meowcaller"
	"go.mau.fi/whatsmeow/types"
)

// The call verbs. Each answers at once with what the daemon needs; how the call goes on after that
// arrives as "callstate" events (callengine.go). Video is refused: it is not built.

func (s *session) engine() (*callEngine, error) {
	e := s.calls.Load()
	if e == nil {
		return nil, errors.New("calls are off in this connector (start it with --calls=live)")
	}
	if e.broken != "" {
		return nil, errors.New(e.broken)
	}
	return e, nil
}

func (s *session) callVerb(r request) error {
	e, err := s.engine()
	if err != nil {
		return err
	}
	var a struct {
		CallID string `json:"callId"`
		To     string `json:"to"`
		Video  bool   `json:"video"`
		On     bool   `json:"on"`
	}
	if len(r.Args) > 0 {
		if err := json.Unmarshal(r.Args, &a); err != nil {
			return err
		}
	}
	if a.Video {
		return errors.New("video calls are not built yet: voice only")
	}
	switch r.Cmd {
	case "call.place":
		return e.place(r.ID, a.To)
	case "call.accept":
		return e.accept(r.ID, a.CallID)
	}
	if r.Cmd == "call.hangup" && e.isPending(a.CallID) {
		if err := e.declinePending(a.CallID); err != nil {
			return err
		}
		ok(r.ID, map[string]any{"callId": a.CallID, "ended": true})
		return nil
	}
	lc := e.get(a.CallID)
	if lc == nil {
		return errorf("no call %q here (it ended, or was never seen by this connector)", a.CallID)
	}
	switch r.Cmd {
	case "call.hangup":
		if !lc.out && !lc.taken.Load() {
			err = lc.call.Reject()
		} else {
			if lc.out && !lc.peerAccepted.Load() {
				e.endOnDevices(lc, "", types.EmptyJID) // still ringing over there: every device of the callee is told
			}
			err = lc.call.Hangup()
		}
		e.ended(lc, "hung up here")
		if err != nil {
			return err
		}
		ok(r.ID, map[string]any{"callId": a.CallID, "ended": true})
	case "call.mute":
		lc.muted.Store(a.On)
		told := e.pickedUp(lc) && e.sendMute(lc, a.On) == nil
		ok(r.ID, map[string]any{"callId": a.CallID, "muted": a.On, "peerTold": told})
	default:
		return errors.New("unknown command: " + r.Cmd)
	}
	return nil
}

func (e *callEngine) accept(id, callID string) error {
	if _, err := e.unhold(callID); err != nil { // a call held from meowcaller goes to it now (callengine_hold.go)
		return err
	}
	lc := e.get(callID)
	if lc == nil || lc.out {
		return errorf("no ringing call %q (it ended, was answered elsewhere, or rang before calls were on)", callID)
	}
	if _, group := lc.call.GroupState(); group {
		return errors.New("group calls are not built yet: answer on the phone")
	}
	if lc.call.IsVideo() {
		return errors.New("video calls are not built yet: answer on the phone")
	}
	if lc.taken.Load() {
		return errorf("call %q is already answered here", callID)
	}
	b, err := newAudioBridge(&lc.muted, func() { e.audioArrived(lc) })
	if err != nil {
		return err
	}
	lc.audio = b
	lc.taken.Store(true)
	lc.call.Receive(remoteSink{b})
	lc.call.Play(micSource{b})
	if err := lc.call.Answer(); err != nil {
		lc.taken.Store(false)
		b.close()
		return err
	}
	e.answered(lc)
	ok(id, e.reply(lc))
	e.refresh(lc, nil)
	return nil
}

func (e *callEngine) audioArrived(lc *liveCall) {
	if !lc.flowing.Swap(true) {
		e.refresh(lc, nil)
	}
}

func (e *callEngine) place(id, to string) error {
	jid, err := types.ParseJID(to)
	if err != nil || to == "" {
		return errorf("'to' must be a chat jid, got %q", to)
	}
	if jid.Server != types.DefaultUserServer && jid.Server != types.HiddenUserServer {
		return errors.New("only one-to-one calls: group calls are not built yet")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	lc := &liveCall{chat: jid.ToNonAD().String(), out: true}
	b, err := newAudioBridge(&lc.muted, func() { e.audioArrived(lc) })
	if err != nil {
		return err
	}
	call, err := e.mc.CallWithOptions(ctx, lc.chat, meowcaller.CallOptions{})
	if err != nil {
		b.close()
		return err
	}
	lc.call, lc.audio = call, b
	lc.taken.Store(true)
	e.limitRinging(lc)
	go e.notePeerDevices(lc)
	call.Receive(remoteSink{b})
	// The microphone joins only once the other side picks up: before that there is no one to hear it.
	call.OnPeerAccept(func() {
		call.Play(micSource{b})
		lc.peerAccepted.Store(true)
		e.refresh(lc, nil)
		if lc.muted.Load() {
			_ = e.sendMute(lc, true) // muted while it rang
		}
	})
	e.placed.Store(call.ID(), lc.chat)
	e.track(lc)
	ok(id, e.reply(lc))
	e.placedRow(lc, "offer", "")
	return nil
}

func (e *callEngine) reply(lc *liveCall) map[string]any {
	m := e.payload(lc, e.stateOf(lc), "", nil)
	m["audioPort"] = lc.audio.port()
	m["audioToken"] = lc.audio.token
	m["audioFormat"] = "s16le 16000 Hz mono, 960-sample frames"
	return m
}
