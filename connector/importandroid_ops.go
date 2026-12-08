package main

import (
	"sort"

	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

// The ids of the ops this importer makes up: a backup keeps the result of an edit or a delete, not the
// message that did it, so each gets a stable id of its own that a re-run reproduces.
const deletedPrefix, editedPrefix = "imp-del-", "imp-edit-"

// revoke: a message deleted for everyone, by its sender or by a group admin.
func (im *importer) revoke(chat string, group bool, r *msgRow, ts int64) map[string]any {
	// a delete is never older than its message; the app reads a chat's ops from its oldest message on
	at := max(ts, r.revokedAt.Int64)
	actorMe, actor := r.fromMe, r.sender
	if r.revokedBy.Valid {
		actorMe, actor = false, r.revokedBy
	}
	p := im.base(chat, group, deletedPrefix+r.key, actorMe, actor, at)
	target, _ := im.senderOf(chat, group, r.fromMe, r.sender)
	p["type"], p["text"] = "text", ""
	p["body"] = protoJSON(&waE2E.Message{ProtocolMessage: &waE2E.ProtocolMessage{
		Key: key(chat, r.fromMe, r.key, groupOnly(group, target)), Type: waE2E.ProtocolMessage_REVOKE.Enum()}})
	return p
}

// edit: the backup holds the text as it reads now, so the message carries it and this op marks it edited.
func (im *importer) edit(chat string, group bool, r *msgRow, msg *waE2E.Message, ts int64) map[string]any {
	text := textOf(msg)
	if text == "" {
		return nil
	}
	at := max(r.edited.Int64, ts)
	p := im.base(chat, group, editedPrefix+r.key, r.fromMe, r.sender, at)
	target, _ := im.senderOf(chat, group, r.fromMe, r.sender)
	p["type"], p["text"] = "text", ""
	p["body"] = protoJSON(&waE2E.Message{ProtocolMessage: &waE2E.ProtocolMessage{
		Key: key(chat, r.fromMe, r.key, groupOnly(group, target)), Type: waE2E.ProtocolMessage_MESSAGE_EDIT.Enum(),
		EditedMessage: &waE2E.Message{Conversation: proto.String(text)}, TimestampMS: proto.Int64(at)}})
	im.counts["edited"]++
	return p
}

func (im *importer) reaction(chat string, group bool, x reactionRow) map[string]any {
	p := im.base(chat, group, x.key, x.fromMe, sqlInt{Int64: x.sender, Valid: x.sender > 0}, x.ts)
	target, _ := im.senderOf(chat, group, x.pFromMe, sqlInt{Int64: x.pSender, Valid: x.pSender > 0})
	sent := x.senderTs
	if sent <= 0 {
		sent = x.ts
	}
	p["type"], p["text"] = "reaction", x.emoji
	p["body"] = protoJSON(&waE2E.Message{ReactionMessage: &waE2E.ReactionMessage{
		Key: key(chat, x.pFromMe, x.pKey, groupOnly(group, target)), Text: proto.String(x.emoji), SenderTimestampMS: proto.Int64(sent)}})
	return p
}

// callMessage: the line a call leaves in a chat. With its call-log entry it becomes the rows a live call
// leaves (offer, accept, terminate), which the app folds into one; without one the backup keeps no
// more than that a call happened.
func (im *importer) callMessage(chat string, group bool, r *msgRow, ts int64) {
	if c := im.extras.calls[r.callLog.Int64]; r.callLog.Valid && c != nil && !c.used {
		im.call(chat, c)
		return
	}
	p := im.base(chat, group, r.key, r.fromMe, r.sender, ts)
	p["type"], p["text"] = "call", "call (the backup keeps no details of it)"
	im.emit("message", p)
	im.counts["callsWithoutDetails"]++
}

func (im *importer) call(chat string, c *callRow) {
	c.used = true
	group := c.group
	media := "audio"
	if c.video {
		media = "video"
	}
	row := func(state, text string, tsMs int64) {
		who := chat
		if c.fromMe {
			who = im.own
		}
		im.emit("message", map[string]any{"source": "import", "chat": chat, "fromMe": c.fromMe, "isGroup": group, "sender": who,
			"id": "call-" + c.id + "-" + state, "ts": tsMs / 1000, "pushName": "", "type": "call", "text": text,
			"call": map[string]any{"callId": c.id, "state": state}})
	}
	row("offer", media+" call offer", c.ts)
	if c.duration > 0 {
		row("accept", "call accept", c.ts)
		row("terminate", "call terminate", c.ts+c.duration*1000)
	} else {
		row("terminate", "call terminate", c.ts)
	}
	im.counts["calls"]++
}

// leftoverCalls: entries of the call log that no call message of an imported chat named.
func (im *importer) leftoverCalls() {
	var rest []*callRow
	for _, c := range im.extras.calls {
		if !c.used {
			rest = append(rest, c)
		}
	}
	sort.Slice(rest, func(i, j int) bool {
		if rest[i].chat != rest[j].chat {
			return rest[i].chat < rest[j].chat
		}
		return rest[i].ts < rest[j].ts
	})
	for _, c := range rest {
		im.call(c.chat, c)
	}
}

func groupOnly(group bool, participant string) string {
	if group {
		return participant
	}
	return ""
}
