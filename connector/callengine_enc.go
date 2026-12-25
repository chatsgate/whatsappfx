package main

import (
	"context"
	"encoding/binary"
	"strconv"

	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

/*
A call whose key cannot be read (25 December 2026).

The key of a call is encrypted for each device. A device that cannot read it says so with
<reject reason="enc" count="1"><registration>…</registration></reject>: it speaks for itself, nobody has declined. Taken for a
decline, it ended a call placed here while two other devices of the callee were ringing (seen 17 December). WhatsApp's own caller
sends that device the offer again with the key encrypted anew; a called device asks at most five times.
*/

const maxKeyRetry = 5

func unreadableKey(ev *events.CallReject) bool { return rejectReason(ev) == "enc" }

// A device of the callee could not read the key of a call placed here: the offer goes to it again.
func (e *callEngine) offerAgain(lc *liveCall, ev *events.CallReject) {
	count := ev.Data.AttrGetter().OptionalInt("count")
	if count < 1 {
		count = 1
	}
	if count >= maxKeyRetry {
		logf("calls: %s %s could not read the key after %d tries: left alone", ev.CallID, ev.From, count)
		return
	}
	err := lc.call.OfferAgain(context.Background(), ev.From, count)
	logf("calls: %s %s could not read the key: offered again with a new one, count %d (err=%v)", ev.CallID, ev.From, count, err)
}

// The key of a call that is answered here could not be read: the caller is asked for it again, as WhatsApp does. False when that
// was asked often enough.
func (e *callEngine) askKeyAgain(offer *events.CallOffer) bool {
	count := 1
	for _, n := range offer.Data.GetChildren() {
		if n.Tag == "enc" {
			count += n.AttrGetter().OptionalInt("count")
		}
	}
	if count > maxKeyRetry {
		return false
	}
	n := encRejectNode(offer.From, offer.CallCreator, offer.CallID, count, e.cli.Store.RegistrationID, e.cli.GenerateMessageID())
	err := e.cli.DangerousInternals().SendNode(context.Background(), n)
	logf("calls: %s its key could not be read: asked for it again, count %d (err=%v)", offer.CallID, count, err)
	return err == nil
}

func encRejectNode(to, creator types.JID, callID string, count int, registration uint32, id types.MessageID) waBinary.Node {
	return waBinary.Node{Tag: "call", Attrs: waBinary.Attrs{"to": to, "id": id}, Content: []waBinary.Node{{
		Tag:     "reject",
		Attrs:   waBinary.Attrs{"call-id": callID, "call-creator": creator, "count": strconv.Itoa(count), "reason": "enc"},
		Content: []waBinary.Node{{Tag: "registration", Content: binary.BigEndian.AppendUint32(nil, registration)}},
	}}}
}
