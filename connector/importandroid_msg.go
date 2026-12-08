package main

import (
	"fmt"
	"path"
	"strings"

	"go.mau.fi/whatsmeow/proto/waCommon"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

// message writes one row as the message event it stands for and returns the ops it implies (an edit
// or a delete, each a message of its own as WhatsApp sends them), which follow the chat's messages.
func (im *importer) message(chat string, group bool, r *msgRow) []map[string]any {
	ts := r.ts.Int64
	if ts <= 0 {
		ts = r.received.Int64
	}
	typ := r.typ.Int64
	switch {
	case ts <= 0 || r.key == "":
		im.counts["skippedNoTimeOrId"]++
		return nil
	case r.callLog.Valid || typ == 90:
		im.callMessage(chat, group, r, ts)
		return nil
	case typ == 7 || r.system.Valid:
		im.counts["skippedSystem"]++
		return nil
	case typ == 15 || typ == 64:
		p := im.base(chat, group, r.key, r.fromMe, r.sender, ts)
		p["type"], p["text"], p["body"] = "text", "", protoJSON(&waE2E.Message{})
		im.emit("message", p)
		im.counts["deleted"]++
		return []map[string]any{im.revoke(chat, group, r, ts)}
	}
	msg, kind := im.body(chat, r)
	if msg == nil {
		im.counts[fmt.Sprintf("skippedType%d", typ)]++
		return nil
	}
	p := im.base(chat, group, r.key, r.fromMe, r.sender, ts)
	p["body"], p["text"] = protoJSON(msg), textOf(msg)
	p["type"] = "text"
	switch {
	case kind != "":
		p["type"], p["media"] = "media", im.mediaBlock(r, kind)
	case msg.PollCreationMessage != nil:
		p["type"] = "poll"
	case msg.ContactMessage != nil || msg.ContactsArrayMessage != nil || msg.LocationMessage != nil:
		p["type"] = "media"
	}
	if r.starred.Bool {
		p["starred"] = true
	}
	if typ == 42 || typ == 43 || typ == 82 {
		p["viewOnce"] = true
	}
	im.emit("message", p)
	im.counts["messages"]++
	if r.edited.Int64 > 0 {
		if op := im.edit(chat, group, r, msg, ts); op != nil {
			return []map[string]any{op}
		}
	}
	return nil
}

func (im *importer) base(chat string, group bool, id string, fromMe bool, sender sqlInt, tsMs int64) map[string]any {
	p := map[string]any{"source": "import", "chat": chat, "fromMe": fromMe, "isGroup": group, "id": id, "ts": tsMs / 1000, "pushName": ""}
	s, pn := im.senderOf(chat, group, fromMe, sender)
	p["sender"] = s
	putIf(p, "senderPn", pn)
	return p
}

// senderOf: who wrote it, as the live connector names them (a group member by the address the group
// uses, with the phone number beside it when that address is a linked-device id).
func (im *importer) senderOf(chat string, group, fromMe bool, sender sqlInt) (string, string) {
	switch {
	case fromMe:
		return im.own, ""
	case group && sender.Valid:
		return im.jid(sender.Int64), im.pnOf(sender.Int64)
	case group:
		return "", ""
	}
	return chat, ""
}

func (im *importer) body(chat string, r *msgRow) (*waE2E.Message, string) {
	ctx := im.context(chat, r)
	text := r.text.String
	typ := r.typ.Int64
	if opts := im.extras.options[r.id]; len(opts) > 0 {
		poll := &waE2E.PollCreationMessage{Name: proto.String(text), ContextInfo: ctx}
		for _, o := range opts {
			poll.Options = append(poll.Options, &waE2E.PollCreationMessage_Option{OptionName: proto.String(o)})
		}
		return &waE2E.Message{PollCreationMessage: poll}, ""
	}
	switch typ {
	case 4, 14:
		return im.contactCard(text, r.id, ctx), ""
	case 5, 16:
		return &waE2E.Message{LocationMessage: &waE2E.LocationMessage{DegreesLatitude: proto.Float64(r.lat.Float64),
			DegreesLongitude: proto.Float64(r.lon.Float64), Name: nonEmpty(r.place.String), Address: nonEmpty(r.address.String), ContextInfo: ctx}}, ""
	}
	if kind := mediaKind(typ, r.mime.String, r.hasMedia.Bool); kind != "" {
		return mediaMessage(kind, r, firstNonEmpty(r.capt.String, text), ctx), kind
	}
	if text == "" {
		return nil, ""
	}
	if ctx != nil {
		return &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{Text: proto.String(text), ContextInfo: ctx}}, ""
	}
	return &waE2E.Message{Conversation: proto.String(text)}, ""
}

func (im *importer) contactCard(name string, row int64, ctx *waE2E.ContextInfo) *waE2E.Message {
	cards := im.extras.vcards[row]
	if len(cards) <= 1 {
		c := &waE2E.ContactMessage{DisplayName: nonEmpty(name), ContextInfo: ctx}
		if len(cards) == 1 {
			c.Vcard = proto.String(cards[0])
		}
		return &waE2E.Message{ContactMessage: c}
	}
	arr := &waE2E.ContactsArrayMessage{DisplayName: nonEmpty(name), ContextInfo: ctx}
	for _, v := range cards {
		arr.Contacts = append(arr.Contacts, &waE2E.ContactMessage{Vcard: proto.String(v)})
	}
	return &waE2E.Message{ContactsArrayMessage: arr}
}

// context: the quote of a reply and the forwarded mark, as WhatsApp carries them.
func (im *importer) context(chat string, r *msgRow) *waE2E.ContextInfo {
	var c *waE2E.ContextInfo
	if r.qKey.String != "" {
		c = &waE2E.ContextInfo{StanzaID: proto.String(r.qKey.String), QuotedMessage: quoted(r.qType.Int64, r.qText.String)}
		who := ""
		switch {
		case r.qFromMe.Bool:
			who = im.own
		case r.qSender.Valid:
			who = im.jid(r.qSender.Int64)
		case !strings.HasSuffix(chat, "@g.us"):
			who = chat
		}
		c.Participant = nonEmpty(who)
	}
	if r.fwd.Valid {
		if c == nil {
			c = &waE2E.ContextInfo{}
		}
		c.IsForwarded = proto.Bool(true)
		c.ForwardingScore = proto.Uint32(uint32(max(1, r.fwd.Int64)))
	}
	return c
}

func quoted(typ int64, text string) *waE2E.Message {
	t := nonEmpty(text)
	switch typ {
	case 1, 42:
		return &waE2E.Message{ImageMessage: &waE2E.ImageMessage{Caption: t}}
	case 3, 13, 43:
		return &waE2E.Message{VideoMessage: &waE2E.VideoMessage{Caption: t}}
	case 2:
		return &waE2E.Message{AudioMessage: &waE2E.AudioMessage{}}
	case 9:
		return &waE2E.Message{DocumentMessage: &waE2E.DocumentMessage{Caption: t}}
	case 20:
		return &waE2E.Message{StickerMessage: &waE2E.StickerMessage{}}
	case 4:
		return &waE2E.Message{ContactMessage: &waE2E.ContactMessage{DisplayName: t}}
	case 5:
		return &waE2E.Message{LocationMessage: &waE2E.LocationMessage{}}
	}
	return &waE2E.Message{Conversation: t}
}

func key(chat string, fromMe bool, id, participant string) *waCommon.MessageKey {
	return &waCommon.MessageKey{RemoteJID: proto.String(chat), FromMe: proto.Bool(fromMe), ID: proto.String(id), Participant: nonEmpty(participant)}
}

func nonEmpty(s string) *string {
	if s == "" {
		return nil
	}
	return proto.String(s)
}

func baseName(p string) string {
	if p == "" {
		return ""
	}
	return path.Base(strings.ReplaceAll(p, "\\", "/"))
}
