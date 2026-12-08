package main

import (
	"database/sql"
	"fmt"
	"strings"
)

// The columns of one message row and the 1:1 tables beside it. A table this database lacks reads as nulls.
type msgRow struct {
	chat, id, sortID            int64
	fromMe                      bool
	key                         string
	sender                      sql.NullInt64
	ts, received                sql.NullInt64
	typ                         sql.NullInt64
	text                        sql.NullString
	starred, hasMedia           sql.NullBool
	path, mime, mediaName, capt sql.NullString
	size, length, secs, pages   sql.NullInt64
	animated                    sql.NullBool
	qKey, qText                 sql.NullString
	qFromMe                     sql.NullBool
	qSender, qType              sql.NullInt64
	fwd                         sql.NullInt64
	edited                      sql.NullInt64
	revokedAt, revokedBy        sql.NullInt64
	lat, lon                    sql.NullFloat64
	place, address              sql.NullString
	system, callLog             sql.NullInt64
}

func (im *importer) side(table, cols string, n int) string {
	if im.tables[table] {
		return cols
	}
	return strings.TrimSuffix(strings.Repeat("null, ", n), ", ")
}

func (im *importer) join(table, alias string) string {
	if !im.tables[table] {
		return ""
	}
	return fmt.Sprintf(" left join %s %s on %s.message_row_id = m._id", table, alias, alias)
}

// messageQuery reads the whole table once, in the order it lies on disk, and lets SQLite sort it by chat
// (the + keeps it off the chat index). Reading a chat at a time through that index costs a random page
// read per message, which on a synced or network drive ran at a few megabytes a second.
func (im *importer) messageQuery() string {
	return "select m.chat_row_id, m._id, m.sort_id, m.from_me, m.key_id, m.sender_jid_row_id, m.timestamp, m.received_timestamp, m.message_type, m.text_data, m.starred, " +
		im.side("message_media", "mm.message_row_id is not null, mm.file_path, mm.mime_type, mm.media_name, mm.media_caption, mm.file_size, mm.file_length, mm.media_duration, mm.page_count, mm.is_animated_sticker", 10) + ", " +
		im.side("message_quoted", "q.key_id, q.text_data, q.from_me, q.sender_jid_row_id, q.message_type", 5) + ", " +
		im.side("message_forwarded", "f.forward_score", 1) + ", " +
		im.side("message_edit_info", "e.edited_timestamp", 1) + ", " +
		im.side("message_revoked", "r.revoke_timestamp, r.admin_jid_row_id", 2) + ", " +
		im.side("message_location", "l.latitude, l.longitude, l.place_name, l.place_address", 4) + ", " +
		im.side("message_system", "s.action_type", 1) + ", " +
		im.side("message_call_log", "c.call_log_row_id", 1) +
		" from message m" + im.join("message_media", "mm") + im.join("message_quoted", "q") + im.join("message_forwarded", "f") +
		im.join("message_edit_info", "e") + im.join("message_revoked", "r") + im.join("message_location", "l") +
		im.join("message_system", "s") + im.join("message_call_log", "c") +
		" where m.timestamp >= ? order by +m.chat_row_id, m.sort_id, m._id"
}

func scanMsg(rows *sql.Rows, r *msgRow) error {
	return rows.Scan(&r.chat, &r.id, &r.sortID, &r.fromMe, &r.key, &r.sender, &r.ts, &r.received, &r.typ, &r.text, &r.starred,
		&r.hasMedia, &r.path, &r.mime, &r.mediaName, &r.capt, &r.size, &r.length, &r.secs, &r.pages, &r.animated,
		&r.qKey, &r.qText, &r.qFromMe, &r.qSender, &r.qType, &r.fwd, &r.edited, &r.revokedAt, &r.revokedBy,
		&r.lat, &r.lon, &r.place, &r.address, &r.system, &r.callLog)
}

type chatRow struct {
	id, jidRow int64
	subject    sql.NullString
	archived   sql.NullBool
}

// open is the chat being written: its key, and the edits and deletes that follow its messages.
type open struct {
	row   int64
	key   string
	group bool
	ops   []map[string]any
}

func (im *importer) chats() error {
	list := map[int64]chatRow{}
	rows, err := im.db.Query("select _id, jid_row_id, subject, archived from chat")
	if err != nil {
		return err
	}
	for rows.Next() {
		var c chatRow
		rows.Scan(&c.id, &c.jidRow, &c.subject, &c.archived)
		list[c.id] = c
	}
	rows.Close()
	msgs, err := im.db.Query(im.messageQuery(), im.opts.sinceMs)
	if err != nil {
		return err
	}
	defer msgs.Close()
	cur := &open{row: -1}
	for msgs.Next() {
		var r msgRow
		if err := scanMsg(msgs, &r); err != nil {
			return err
		}
		if r.chat != cur.row {
			im.endChat(cur)
			cur = im.beginChat(r.chat, list)
		}
		if cur.key == "" {
			im.counts["skippedNoChat"]++
		} else {
			cur.ops = append(cur.ops, im.message(cur.key, cur.group, &r)...)
		}
		if im.rows++; im.rows%5000 == 0 {
			im.emit("import.progress", map[string]any{"rows": im.rows})
		}
	}
	if err := msgs.Err(); err != nil {
		return err
	}
	im.endChat(cur)
	return nil
}

// beginChat writes a conversation's record; its key is "" when the backup has no chat or no address for it.
func (im *importer) beginChat(row int64, list map[int64]chatRow) *open {
	im.pendingChat = nil
	c, ok := list[row]
	key := ""
	if ok {
		key = im.chatKey(c.jidRow)
	}
	o := &open{row: row, key: key, group: strings.HasSuffix(key, "@g.us")}
	if key == "" {
		return o
	}
	rec := map[string]any{"jid": key, "archived": c.archived.Bool, "unreadCount": 0, "source": "import"}
	putIf(rec, "name", c.subject.String)
	putIf(rec, "labels", im.labelsOf(key))
	// written with its first message: a chat holding only system lines (about half of them in a business number's backup) is not one
	im.pendingChat = rec
	return o
}

// endChat: what later messages did to this chat's messages (edits, deletes, reactions), after them.
func (im *importer) endChat(o *open) {
	if o.key == "" {
		return
	}
	for _, op := range o.ops {
		im.emit("message", op)
	}
	for _, x := range im.extras.reactions[o.row] {
		im.emit("message", im.reaction(o.key, o.group, x))
		im.counts["reactions"]++
	}
	delete(im.extras.reactions, o.row)
	im.pendingChat = nil
}
