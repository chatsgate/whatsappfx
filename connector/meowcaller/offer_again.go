package meowcaller

import (
	"context"
	"errors"
	"fmt"
	"strconv"

	"google.golang.org/protobuf/proto"

	waBinary "go.mau.fi/whatsmeow/binary"
	"go.mau.fi/whatsmeow/types"

	"github.com/purpshell/meowcaller/signaling"
)

// OfferAgain sends the offer of an outgoing, still unanswered call to one device of the callee once more, with the call key
// encrypted in a new session: that device answered the first one with <reject reason="enc">. Nothing about the call here changes,
// and the server's answer to this offer is not taken for one to the call's own.
func (c *Call) OfferAgain(ctx context.Context, dev types.JID, count int) error {
	e, cli := c.eng, c.eng.c.wa
	e.mu.Lock()
	m := e.calls[c.id]
	if m == nil || m.direction != CallDirectionOutgoing || len(m.callKey) == 0 {
		e.mu.Unlock()
		return errors.New("meowcaller: no outgoing call with a key")
	}
	key, creator, peer, video := append([]byte(nil), m.callKey...), m.creator, m.from, m.localVideo
	e.mu.Unlock()

	plaintext, err := callKeyPlaintext(key)
	if err != nil {
		return err
	}
	di := cli.DangerousInternals()
	bundle := di.FetchPreKeysNoError(ctx, []types.JID{dev})[dev]
	if bundle == nil {
		return fmt.Errorf("no keys of %s to be had", dev)
	}
	enc, _, err := di.EncryptMessageForDevice(ctx, plaintext, dev, bundle, nil, nil)
	if err != nil {
		return err
	}
	ciphertext, ok := enc.Content.([]byte)
	if !ok {
		return errors.New("enc node has no ciphertext")
	}
	identity, err := proto.Marshal(cli.Store.Account)
	if err != nil {
		return err
	}
	var token []byte
	if pt, err := cli.Store.PrivacyTokens.GetPrivacyToken(ctx, peer.ToNonAD()); err == nil && pt != nil {
		token = pt.Token
	}
	offer := offerAgainNode(c.id, dev, creator, signaling.OfferDeviceKey{DeviceJid: dev, Ciphertext: ciphertext, EncType: enc.AttrGetter().String("type")}, token, identity, video, count)
	id := cli.GenerateMessageID()
	offer.Attrs["id"] = id
	e.repeated.Store(id, true)
	return di.SendNode(ctx, offer)
}

func offerAgainNode(callID string, dev, creator types.JID, key signaling.OfferDeviceKey, token, identity []byte, video bool, count int) waBinary.Node {
	offer := signaling.BuildOffer(&signaling.OfferParams{CallID: callID, To: dev, CallCreator: creator, DeviceKeys: []signaling.OfferDeviceKey{key},
		PrivacyToken: token, Capability: signaling.CapabilityOffer, DeviceIdentity: identity, Video: video})
	parts := offer.GetChildren()[0].GetChildren()
	for i := range parts {
		if parts[i].Tag == "enc" {
			parts[i].Attrs["count"] = strconv.Itoa(count)
		}
	}
	return offer
}
