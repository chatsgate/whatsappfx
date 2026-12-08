package main

import (
	"database/sql"
	"slices"
	"strings"
)

/*
WhatsApp Business labels. The tables moved between app versions (msgstore.db or wa.db; "labeled_jid" with a
jid row id or "labeled_jids" with the jid as text), so whichever are there is read, and a database without
them simply brings no labels. A label goes onto the chat's record, by name.
*/
func (im *importer) loadLabels() {
	im.labels = map[string][]string{}
	for _, db := range []*sql.DB{im.db, im.wa} {
		if db != nil {
			im.labelsFrom(db)
		}
	}
}

func (im *importer) labelsFrom(db *sql.DB) {
	nameCol := firstColumn(db, "labels", "label_name", "name")
	if nameCol == "" {
		return
	}
	for _, link := range []string{"labeled_jid", "labeled_jids"} {
		col := firstColumn(db, link, "jid_row_id", "jid")
		if col == "" {
			continue
		}
		rows, err := db.Query("select l." + nameCol + ", x." + col + " from " + link + " x join labels l on l._id = x.label_id")
		if err != nil {
			logf("labels not read from %s: %v", link, err)
			continue
		}
		for rows.Next() {
			var name sql.NullString
			var key string
			if col == "jid_row_id" {
				var id sql.NullInt64
				rows.Scan(&name, &id)
				key = im.chatKey(id.Int64)
			} else {
				var jid sql.NullString
				rows.Scan(&name, &jid)
				key = jid.String
			}
			n := strings.TrimSpace(name.String)
			if key != "" && n != "" && !slices.Contains(im.labels[key], n) {
				im.labels[key] = append(im.labels[key], n)
				im.counts["labelled"]++
			}
		}
		rows.Close()
	}
}

// firstColumn is the first of the wanted columns the table has, "" when the table or all of them are missing.
func firstColumn(db *sql.DB, table string, want ...string) string {
	rows, err := db.Query("select name from pragma_table_info(?)", table)
	if err != nil {
		return ""
	}
	defer rows.Close()
	have := map[string]bool{}
	for rows.Next() {
		var n string
		rows.Scan(&n)
		have[n] = true
	}
	for _, w := range want {
		if have[w] {
			return w
		}
	}
	return ""
}

func (im *importer) labelsOf(key string) string {
	return strings.Join(im.labels[key], ", ")
}

// leftoverLabels: a labelled chat with no message to bring (a customer tagged but only system lines) still gets its record.
func (im *importer) leftoverLabels() {
	keys := make([]string, 0, len(im.labels))
	for k := range im.labels {
		if !im.labelWritten[k] {
			keys = append(keys, k)
		}
	}
	slices.Sort(keys)
	for _, k := range keys {
		im.emit("chat", map[string]any{"jid": k, "labels": im.labelsOf(k), "unreadCount": 0, "source": "import"})
	}
}
