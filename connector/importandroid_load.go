package main

import (
	"database/sql"
	"strings"
)

type reactionRow struct {
	fromMe   bool
	key      string
	sender   int64
	ts       int64
	emoji    string
	senderTs int64
	pKey     string
	pFromMe  bool
	pSender  int64
}

type callRow struct {
	id, chat      string
	fromMe, video bool
	group, used   bool
	ts, duration  int64
}

type sqlInt = sql.NullInt64

type sideTables struct {
	reactions map[int64][]reactionRow
	vcards    map[int64][]string
	options   map[int64][]string
	calls     map[int64]*callRow
}

func (im *importer) loadTables() error {
	im.tables = map[string]bool{}
	rows, err := im.db.Query("select name from sqlite_master where type = 'table'")
	if err != nil {
		return err
	}
	defer rows.Close()
	for rows.Next() {
		var n string
		rows.Scan(&n)
		im.tables[n] = true
	}
	return rows.Err()
}

func (im *importer) loadJids() error {
	im.jids = map[int64]jidRow{}
	im.lidPn = map[int64]int64{}
	rows, err := im.db.Query("select _id, user, server, raw_string from jid")
	if err != nil {
		return err
	}
	defer rows.Close()
	for rows.Next() {
		var id int64
		var user, server, raw sql.NullString
		rows.Scan(&id, &user, &server, &raw)
		im.jids[id] = jidRow{user.String, server.String, raw.String}
	}
	if !im.tables["jid_map"] {
		return rows.Err()
	}
	m, err := im.db.Query("select lid_row_id, jid_row_id from jid_map")
	if err != nil {
		return err
	}
	defer m.Close()
	for m.Next() {
		var lid, pn int64
		m.Scan(&lid, &pn)
		im.lidPn[lid] = pn
	}
	return m.Err()
}

// jid is a row as WhatsApp addresses it, without a device part: user@server.
func (im *importer) jid(id int64) string {
	j, ok := im.jids[id]
	if !ok {
		return ""
	}
	if j.user == "" || j.server == "" {
		return j.raw
	}
	user, _, _ := strings.Cut(j.user, ":")
	return user + "@" + j.server
}

// pnOf is the phone-number jid behind a LID row, "" when the backup does not know it.
func (im *importer) pnOf(id int64) string {
	if j, ok := im.jids[id]; !ok || j.server != "lid" {
		return ""
	}
	if pn, ok := im.lidPn[id]; ok {
		return im.jid(pn)
	}
	return ""
}

// chatKey names a chat by its phone number when the backup knows it, so one person is one chat and
// an agent sees a number rather than a linked-device id.
func (im *importer) chatKey(id int64) string {
	if pn := im.pnOf(id); pn != "" {
		return pn
	}
	return im.jid(id)
}

func (im *importer) loadSides() error {
	im.extras = sideTables{reactions: map[int64][]reactionRow{}, vcards: map[int64][]string{}, options: map[int64][]string{}, calls: map[int64]*callRow{}}
	if im.tables["message_add_on_reaction"] {
		if err := im.loadReactions(); err != nil {
			return err
		}
	}
	if im.tables["message_vcard"] {
		if err := im.loadStrings("select message_row_id, vcard from message_vcard order by _id", im.extras.vcards); err != nil {
			return err
		}
	}
	if im.tables["message_poll_option"] {
		if err := im.loadStrings("select message_row_id, option_name from message_poll_option order by _id", im.extras.options); err != nil {
			return err
		}
	}
	if im.tables["call_log"] {
		return im.loadCalls()
	}
	return nil
}

func (im *importer) loadReactions() error {
	// max(): a reaction is never older than its message, and the app reads a chat's reactions from its oldest message on
	rows, err := im.db.Query(`select a.chat_row_id, a.from_me, a.key_id, a.sender_jid_row_id, max(a.timestamp, p.timestamp), r.reaction, r.sender_timestamp,
		p.key_id, p.from_me, p.sender_jid_row_id
		from message_add_on a join message_add_on_reaction r on r.message_add_on_row_id = a._id
		join message p on p._id = a.parent_message_row_id where a.timestamp >= ? order by a.timestamp`, im.opts.sinceMs)
	if err != nil {
		return err
	}
	defer rows.Close()
	for rows.Next() {
		var chat int64
		var r reactionRow
		var key, emoji, pKey sql.NullString
		var sender, pSender, senderTs sql.NullInt64
		if err := rows.Scan(&chat, &r.fromMe, &key, &sender, &r.ts, &emoji, &senderTs, &pKey, &r.pFromMe, &pSender); err != nil {
			return err
		}
		r.key, r.emoji, r.pKey, r.sender, r.pSender, r.senderTs = key.String, emoji.String, pKey.String, sender.Int64, pSender.Int64, senderTs.Int64
		if r.key != "" && r.pKey != "" {
			im.extras.reactions[chat] = append(im.extras.reactions[chat], r)
		}
	}
	return rows.Err()
}

func (im *importer) loadStrings(q string, into map[int64][]string) error {
	rows, err := im.db.Query(q)
	if err != nil {
		return err
	}
	defer rows.Close()
	for rows.Next() {
		var id int64
		var s sql.NullString
		rows.Scan(&id, &s)
		if s.String != "" {
			into[id] = append(into[id], s.String)
		}
	}
	return rows.Err()
}

func (im *importer) loadCalls() error {
	rows, err := im.db.Query("select _id, call_id, jid_row_id, group_jid_row_id, from_me, timestamp, video_call, duration from call_log where timestamp >= ?", im.opts.sinceMs)
	if err != nil {
		return err
	}
	defer rows.Close()
	for rows.Next() {
		c := &callRow{}
		var row int64
		var id sql.NullString
		var peer, group, duration sql.NullInt64
		var video sql.NullBool
		if err := rows.Scan(&row, &id, &peer, &group, &c.fromMe, &c.ts, &video, &duration); err != nil {
			return err
		}
		c.id, c.video, c.duration, c.chat = id.String, video.Bool, duration.Int64, im.chatKey(peer.Int64)
		if group.Int64 > 0 {
			c.chat, c.group = im.chatKey(group.Int64), true
		}
		if c.id != "" && c.chat != "" {
			im.extras.calls[row] = c
		}
	}
	return rows.Err()
}

// contacts: the names the backup holds, under the linked-device id and under the phone number both,
// since a chat is filed under its number and a group sender may be named by either.
func (im *importer) contacts() {
	if im.tables["lid_display_name"] {
		rows, err := im.db.Query("select lid_row_id, display_name from lid_display_name where display_name is not null and display_name <> ''")
		if err == nil {
			for rows.Next() {
				var id int64
				var name string
				rows.Scan(&id, &name)
				im.contact(im.jid(id), "pushName", name)
				im.contact(im.pnOf(id), "pushName", name)
			}
			rows.Close()
		}
	}
	if im.wa != nil {
		im.waContacts()
	}
}

func (im *importer) waContacts() {
	rows, err := im.wa.Query("select jid, display_name, given_name, wa_name from wa_contacts")
	if err != nil {
		logf("wa.db: no contacts read: %v", err)
		return
	}
	defer rows.Close()
	for rows.Next() {
		var jid, full, first, push sql.NullString
		rows.Scan(&jid, &full, &first, &push)
		if !strings.Contains(jid.String, "@") || full.String == "" && first.String == "" && push.String == "" {
			continue
		}
		d := map[string]any{"jid": jid.String, "source": "import"}
		putIf(d, "fullName", full.String)
		putIf(d, "firstName", first.String)
		putIf(d, "pushName", push.String)
		im.emit("contact", d)
		im.counts["contacts"]++
	}
}

func (im *importer) contact(jid, field, name string) {
	if jid == "" || name == "" {
		return
	}
	im.emit("contact", map[string]any{"jid": jid, field: name, "source": "import"})
	im.counts["contacts"]++
}

func putIf(m map[string]any, k, v string) {
	if v != "" {
		m[k] = v
	}
}
