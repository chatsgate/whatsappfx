package main

import (
	"context"
	"encoding/json"

	"go.mau.fi/whatsmeow"
	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

// Call signalling as a "call" event shaped like a message, so the Java side journals and indexes it
// on the message path. One row per state: the id carries the state, so an offer and the terminate
// that follows it are both kept rather than the second being dropped as a duplicate of the first.
// Answering and placing are in callengine*.go, and only when the connector runs with --calls=live.
func (s *session) onCall(raw any) {
	eng := s.calls.Load()
	switch e := raw.(type) {
	case *events.CallOffer:
		if ended, reason := offerEnded(e.Data); ended {
			s.endedElsewhere(e.BasicCallMeta, reason)
			return
		}
		if eng != nil {
			eng.noteOffer(e.BasicCallMeta)
		}
		s.emitCall("offer", e.BasicCallMeta, mediaOfOffer(e.Data), "", e.RemotePlatform)
	case *events.CallOfferNotice:
		s.emitCall("offer", e.BasicCallMeta, e.Media, e.Type, "")
	case *events.CallPreAccept:
		if eng != nil {
			eng.peerPreaccepted(e.BasicCallMeta)
		}
	case *events.CallAccept:
		if eng != nil {
			eng.peerAccepted(e.BasicCallMeta)
		}
		s.emitCall("accept", e.BasicCallMeta, "", "", e.RemotePlatform)
	case *events.CallTerminate:
		if e.CallID != "" { // without one: a stray device's, kept from the call engine (callengine_accept.go)
			s.emitCall("terminate", e.BasicCallMeta, "", e.Reason, "")
		}
	case *events.CallReject:
		if e.CallID != "" {
			// A linked device (not the phone) turning a call down for itself (reason="busy") speaks for that device
			// only: the phone rings on and may still pick up (callengine_hold.go). Kept as its own row so neither
			// the call card nor the timeline reads it as the call being declined. A reject with no reason is the
			// person's Decline on that device, and a decline.
			if rejectForItself(e) {
				s.emitCall("devreject", e.BasicCallMeta, "", "", "")
			} else {
				s.emitCall("reject", e.BasicCallMeta, "", "", "")
			}
		}
	}
}

// WhatsApp tells this device that a call it rang for is over (most often: picked up on the phone) with
// a second offer carrying is_call_ended / terminate_reason. Recorded as one more offer it was dropped as
// a duplicate, and the PC went on ringing until its card gave up.
func offerEnded(n *waBinary.Node) (bool, string) {
	if n == nil {
		return false, ""
	}
	ag := n.AttrGetter()
	reason := ag.OptionalString("terminate_reason")
	return ag.OptionalString("is_call_ended") == "1" || reason != "", reason
}

// Answered elsewhere is recorded as an accept, which the call card shows as "picked up on another
// device"; any other end as a terminate with its reason. A call ringing in the call engine is closed on
// our side only: nothing is sent, since a terminate or reject from here could end the call on the phone.
func (s *session) endedElsewhere(m types.BasicCallMeta, reason string) {
	if reason == "accepted_elsewhere" {
		s.emitCall("accept", m, "", "elsewhere", "")
	} else {
		s.emitCall("terminate", m, "", reason, "")
	}
	if e := s.calls.Load(); e != nil {
		e.endPending(m.CallID, firstNonEmpty(reason, "ended elsewhere"))
		if lc := e.get(m.CallID); lc != nil && !lc.out && !lc.taken.Load() {
			e.ended(lc, firstNonEmpty(reason, "ended elsewhere"))
		}
	}
}

func mediaOfOffer(n *waBinary.Node) string {
	if n != nil {
		if _, isVideo := n.GetOptionalChildByTag("video"); isVideo {
			return "video"
		}
	}
	return "audio"
}

func (s *session) emitCall(state string, m types.BasicCallMeta, media, detail, platform string) {
	creator := m.CallCreator.ToNonAD()
	isGroup := !m.GroupJID.IsEmpty()
	placed := ""
	if e := s.calls.Load(); e != nil {
		placed = e.placedTo(m.CallID)
	}
	chat, fromMe := callChat(creator, m.From.ToNonAD(), placed, s.ownJIDs())
	if isGroup {
		chat = m.GroupJID
	}
	call := map[string]any{"callId": m.CallID, "state": state, "from": m.From.String()}
	if media != "" {
		call["media"] = media
	}
	if detail != "" {
		call["detail"] = detail
	}
	if platform != "" {
		call["platform"] = platform
	}
	if !m.CallCreatorAlt.IsEmpty() {
		call["creatorAlt"] = m.CallCreatorAlt.ToNonAD().String()
	}
	p := map[string]any{
		"source": "live", "chat": chat.String(), "sender": creator.String(), "fromMe": fromMe,
		"isGroup": isGroup, "id": "call-" + m.CallID + "-" + state, "ts": m.Timestamp.Unix(),
		"type": "call", "text": callText(state, media, detail), "call": call,
	}
	theirs := ""
	if !fromMe {
		theirs = altPn(m.CallCreatorAlt) // of a call of ours the creator's number is our own
	}
	if v := firstNonEmpty(s.pn(chat), theirs); v != "" && !isGroup {
		p["chatPn"] = v
	}
	if v := firstNonEmpty(s.pn(creator), altPn(m.CallCreatorAlt)); v != "" {
		p["senderPn"] = v
	}
	emit("call", p)
}

// The chat a call belongs to, and whether it is ours. The creator is the person who called, under a phone number or a LID, so for a
// call of ours it is this account: the chat is then the person called, known from the placing here or from who sent the stanza.
func callChat(creator, from types.JID, placed string, own []types.JID) (types.JID, bool) {
	mine := func(j types.JID) bool {
		for _, o := range own {
			if j.User == o.User && j.Server == o.Server {
				return true
			}
		}
		return false
	}
	if to, err := types.ParseJID(placed); placed != "" && err == nil {
		return to, true
	}
	if !mine(creator) {
		return creator, false
	}
	if !from.IsEmpty() && !mine(from) {
		return from, true
	}
	return creator, true
}

func (s *session) ownJIDs() []types.JID {
	return ownJIDs(s.cli())
}

func ownJIDs(c *whatsmeow.Client) []types.JID {
	var out []types.JID
	if c == nil || c.Store == nil {
		return out
	}
	if c.Store.ID != nil {
		out = append(out, c.Store.ID.ToNonAD())
	}
	if lid := c.Store.GetLID(); !lid.IsEmpty() {
		out = append(out, lid.ToNonAD())
	}
	return out
}

func altPn(j types.JID) string {
	if j.IsEmpty() || j.Server != types.DefaultUserServer {
		return ""
	}
	return j.ToNonAD().String()
}

func callText(state, media, detail string) string {
	t := "call " + state
	if media != "" {
		t = media + " " + t
	}
	if detail != "" {
		t += " (" + detail + ")"
	}
	return t
}

// Declines an incoming call. The caller sees it as declined, as if the phone's red button had been
// pressed; the phone itself may still ring until WhatsApp tells it the call ended.
func (s *session) callReject(r request) error {
	var a struct {
		From   string `json:"from"`
		CallID string `json:"callId"`
	}
	if err := json.Unmarshal(r.Args, &a); err != nil {
		return err
	}
	from, err := types.ParseJID(a.From)
	if err != nil {
		return err
	}
	if a.CallID == "" {
		return errorf("callId is required")
	}
	// With the call engine on, meowcaller has preaccepted the offer and may already be talking to the
	// relay: it has to be the one that declines, or its side of the call lives on after the decline.
	if e := s.calls.Load(); e != nil {
		if e.isPending(a.CallID) { // rang here, never taken up: nothing of it was sent before this reject
			if err := e.declinePending(a.CallID); err != nil {
				return err
			}
			ok(r.ID, map[string]any{"rejected": a.CallID, "from": from.ToNonAD().String(), "via": "calls"})
			return nil
		}
		if lc := e.get(a.CallID); lc != nil && !lc.out && !lc.taken.Load() {
			err := lc.call.Reject()
			e.ended(lc, "declined here")
			if err != nil {
				return err
			}
			ok(r.ID, map[string]any{"rejected": a.CallID, "from": from.ToNonAD().String(), "via": "calls"})
			return nil
		}
	}
	if err := s.cli().RejectCall(context.Background(), from, a.CallID); err != nil {
		return err
	}
	ok(r.ID, map[string]any{"rejected": a.CallID, "from": from.ToNonAD().String()})
	return nil
}
