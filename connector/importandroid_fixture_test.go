package main

import (
	"database/sql"
	"os"
	"path/filepath"
	"testing"
)

// A made-up Android backup: invented people on fictional 555-01xx numbers, a handful of messages of
// every kind the importer handles, and a Media folder with some of the files and not others.
const (
	fxT        = int64(1765000000000)
	fxAsha     = "15550100001@s.whatsapp.net"
	fxAshaLid  = "90000000000001@lid"
	fxRavi     = "15550100002@s.whatsapp.net"
	fxMeeraLid = "90000000000003@lid"
	fxGroup    = "120363000000000077@g.us"
	fxQuiet    = "15550100004@s.whatsapp.net"
	fxOwn      = "15550100009"
)

var fxSchema = []string{
	"create table jid (_id integer primary key, user text, server text, agent integer, device integer, type integer, raw_string text)",
	"create table jid_map (lid_row_id integer primary key, jid_row_id integer, sort_id integer)",
	"create table lid_display_name (lid_row_id integer primary key, display_name text, username text)",
	"create table chat (_id integer primary key, jid_row_id integer, hidden integer, subject text, archived integer)",
	"create table message (_id integer primary key, chat_row_id integer, from_me integer, key_id text, sender_jid_row_id integer, timestamp integer, received_timestamp integer, message_type integer, text_data text, starred integer, sort_id integer)",
	"create table message_media (message_row_id integer primary key, chat_row_id integer, file_path text, mime_type text, media_name text, media_caption text, file_size integer, file_length integer, media_duration integer, page_count integer, is_animated_sticker integer)",
	"create table message_quoted (message_row_id integer primary key, key_id text, text_data text, from_me integer, sender_jid_row_id integer, message_type integer)",
	"create table message_forwarded (message_row_id integer primary key, forward_score integer)",
	"create table message_edit_info (message_row_id integer primary key, original_key_id text, edited_timestamp integer, sender_timestamp integer)",
	"create table message_revoked (message_row_id integer primary key, revoked_key_id text, admin_jid_row_id integer, revoke_timestamp integer)",
	"create table message_location (message_row_id integer primary key, latitude real, longitude real, place_name text, place_address text)",
	"create table message_system (message_row_id integer primary key, action_type integer)",
	"create table message_call_log (message_row_id integer primary key, call_log_row_id integer)",
	"create table message_add_on (_id integer primary key, chat_row_id integer, from_me integer, key_id text, sender_jid_row_id integer, parent_message_row_id integer, timestamp integer, message_add_on_type integer)",
	"create table message_add_on_reaction (message_add_on_row_id integer primary key, reaction text, sender_timestamp integer)",
	"create table message_vcard (_id integer primary key, message_row_id integer, vcard text)",
	"create table message_poll_option (_id integer primary key, message_row_id integer, option_name text)",
	"create table call_log (_id integer primary key, jid_row_id integer, from_me integer, call_id text, timestamp integer, video_call integer, duration integer, group_jid_row_id integer)",
	"create table labels (_id integer primary key, label_name text, color_id integer)",
	"create table labeled_jid (_id integer primary key, label_id integer, jid_row_id integer)",
}

// fxRows: table, then the values of one row, in the order of the insert's columns.
var fxRows = []struct {
	sql  string
	args []any
}{
	{"insert into jid (_id, user, server, raw_string) values (?, ?, ?, ?)", []any{1, "15550100001", "s.whatsapp.net", fxAsha}},
	{"insert into jid (_id, user, server, raw_string) values (?, ?, ?, ?)", []any{2, "90000000000001", "lid", fxAshaLid}},
	{"insert into jid (_id, user, server, raw_string) values (?, ?, ?, ?)", []any{3, "15550100002", "s.whatsapp.net", fxRavi}},
	{"insert into jid (_id, user, server, raw_string) values (?, ?, ?, ?)", []any{4, "90000000000003", "lid", fxMeeraLid}},
	{"insert into jid (_id, user, server, raw_string) values (?, ?, ?, ?)", []any{5, "120363000000000077", "g.us", fxGroup}},
	{"insert into jid (_id, user, server, raw_string) values (?, ?, ?, ?)", []any{6, "15550100004", "s.whatsapp.net", fxQuiet}},
	{"insert into chat values (?, ?, 0, ?, ?)", []any{15, 6, nil, 0}},
	{"insert into jid_map values (?, ?, ?)", []any{2, 1, 1}},
	{"insert into lid_display_name values (?, ?, ?)", []any{2, "Asha", nil}},
	{"insert into lid_display_name values (?, ?, ?)", []any{4, "Meera", nil}},
	{"insert into chat values (?, ?, 0, ?, ?)", []any{10, 2, nil, 0}},
	{"insert into chat values (?, ?, 0, ?, ?)", []any{11, 1, nil, 0}},
	{"insert into chat values (?, ?, 0, ?, ?)", []any{12, 3, nil, 0}},
	{"insert into chat values (?, ?, 0, ?, ?)", []any{13, 5, "Trip planning", 1}},
	{"insert into chat values (?, ?, 0, ?, ?)", []any{14, 4, nil, 0}},
	{"insert into labels values (?, ?, 0)", []any{1, "New customer"}},
	{"insert into labels values (?, ?, 0)", []any{2, "Follow up"}},
	{"insert into labeled_jid values (?, ?, ?)", []any{1, 1, 2}},
	{"insert into labeled_jid values (?, ?, ?)", []any{2, 2, 1}},
	{"insert into labeled_jid values (?, ?, ?)", []any{3, 2, 6}},
}

// fxMsg: _id, chat, from_me, key, sender, ts offset (s), type, text, starred
var fxMsgs = [][]any{
	{100, 10, 0, "A1", nil, 0, 0, "Hello there", 0},
	{101, 10, 1, "A2", nil, 60, 0, "Hi Asha", 0},
	{102, 10, 0, "A3", nil, 120, 1, "the view", 0},
	{103, 10, 0, "A4", nil, 180, 2, nil, 0},
	{104, 10, 1, "A5", nil, 240, 9, nil, 0},
	{105, 10, 0, "A6", nil, 250, 15, nil, 0},
	{106, 10, 1, "A7", nil, 300, 0, "See you at ten", 1},
	{107, 10, 0, "A8", nil, 350, 3, nil, 0},
	{108, 10, 0, "A9", nil, 360, 7, nil, 0},
	{109, 10, 0, "A10", nil, 370, 87, nil, 0},
	{110, 10, 0, "A11", nil, 700, 90, nil, 0},
	{111, 11, 0, "A12", nil, 600, 20, nil, 0},
	{120, 12, 0, "R1", nil, 0, 4, "Dev", 0},
	{121, 12, 1, "R2", nil, 30, 5, nil, 0},
	{122, 12, 0, "R3", nil, 60, 90, nil, 0},
	{130, 13, 0, "G1", 2, 0, 0, "Who brings maps?", 0},
	{131, 13, 0, "G2", 3, 30, 66, "Which day?", 0},
	{132, 13, 0, "G3", 3, 60, 64, nil, 0},
	{140, 14, 0, "M1", nil, 0, 0, "Namaste", 0},
	{150, 15, 0, "Q1", nil, 0, 7, nil, 0},
}

var fxSide = []struct {
	sql  string
	args []any
}{
	{"insert into message_media (message_row_id, file_path, mime_type, media_caption, file_size) values (?, ?, ?, ?, ?)", []any{102, "Media/WhatsApp Business Images/IMG-20251206-WA0001.jpg", "image/jpeg", "the view", 4}},
	{"insert into message_media (message_row_id, file_path, mime_type, media_duration, file_size) values (?, ?, ?, ?, ?)", []any{103, "Media/WhatsApp Business Voice Notes/202549/PTT-20251206-WA0002.opus", "audio/ogg; codecs=opus", 7, 4}},
	{"insert into message_media (message_row_id, file_path, mime_type, media_name, page_count, file_size) values (?, ?, ?, ?, ?, ?)", []any{104, "Media/WhatsApp Business Documents/Sent/DOC-20251206-WA0003", "application/pdf", "menu.pdf", 2, 4}},
	{"insert into message_media (message_row_id, file_path, mime_type, media_duration) values (?, ?, ?, ?)", []any{107, "Media/WhatsApp Business Video/VID-20251206-WA0004.mp4", "video/mp4", 12}},
	{"insert into message_media (message_row_id, file_path, mime_type, is_animated_sticker) values (?, ?, ?, ?)", []any{111, "Media/WhatsApp Business Stickers/STK-20251206-WA0005.webp", "image/webp", 1}},
	{"insert into message_quoted values (?, ?, ?, ?, ?, ?)", []any{101, "A1", "Hello there", 0, nil, 0}},
	{"insert into message_forwarded values (?, ?)", []any{102, 3}},
	{"insert into message_revoked values (?, ?, ?, ?)", []any{105, "RV1", nil, fxT + 400000}},
	{"insert into message_revoked values (?, ?, ?, ?)", []any{132, "RV2", 1, fxT + 90000}},
	{"insert into message_edit_info values (?, ?, ?, ?)", []any{106, "A7", fxT + 500000, fxT + 500000}},
	{"insert into message_location values (?, ?, ?, ?, ?)", []any{121, 12.5, 77.25, "Station", nil}},
	{"insert into message_system values (?, ?)", []any{108, 67}},
	{"insert into message_system values (?, ?)", []any{150, 67}},
	{"insert into message_call_log values (?, ?)", []any{110, 1}},
	{"insert into message_vcard (message_row_id, vcard) values (?, ?)", []any{120, "BEGIN:VCARD\nFN:Dev\nEND:VCARD"}},
	{"insert into message_poll_option (message_row_id, option_name) values (?, ?)", []any{131, "Sat"}},
	{"insert into message_poll_option (message_row_id, option_name) values (?, ?)", []any{131, "Sun"}},
	{"insert into message_add_on values (?, ?, ?, ?, ?, ?, ?, 56)", []any{1, 13, 0, "X1", 3, 130, fxT + 20000}},
	{"insert into message_add_on values (?, ?, ?, ?, ?, ?, ?, 56)", []any{2, 13, 1, "X2", nil, 130, fxT + 25000}},
	{"insert into message_add_on values (?, ?, ?, ?, ?, ?, ?, 56)", []any{3, 10, 0, "X3", nil, 101, fxT + 90000}},
	{"insert into message_add_on_reaction values (?, ?, ?)", []any{1, "👍", fxT + 20000}},
	{"insert into message_add_on_reaction values (?, ?, ?)", []any{2, "❤️", fxT + 25000}},
	{"insert into message_add_on_reaction values (?, ?, ?)", []any{3, "🙏", fxT + 90000}},
	{"insert into call_log values (?, ?, ?, ?, ?, ?, ?, ?)", []any{1, 1, 0, "CALL1", fxT + 700000, 0, 65, nil}},
	{"insert into call_log values (?, ?, ?, ?, ?, ?, ?, ?)", []any{2, 3, 1, "CALL2", fxT + 800000, 1, 0, nil}},
}

// fxFiles are in the backup; the video of A8 is not, and the document lost its name to Drive's added extension.
var fxFiles = []string{
	"Media/WhatsApp Business Images/IMG-20251206-WA0001.jpg",
	"Media/WhatsApp Business Voice Notes/202549/PTT-20251206-WA0002.opus",
	"Media/WhatsApp Business Documents/Sent/DOC-20251206-WA0003.pdf",
	"Media/WhatsApp Business Stickers/STK-20251206-WA0005.webp",
}

// makeFixture writes the made-up backup into dir: db/msgstore.db and Media/.
func makeFixture(t *testing.T, dir string) {
	t.Helper()
	os.MkdirAll(filepath.Join(dir, "db"), 0o755)
	db, err := sql.Open("sqlite3", "file:"+filepath.ToSlash(filepath.Join(dir, "db", "msgstore.db")))
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	exec := func(q string, args ...any) {
		if _, err := db.Exec(q, args...); err != nil {
			t.Fatalf("%s: %v", q, err)
		}
	}
	for _, s := range fxSchema {
		exec(s)
	}
	for _, r := range fxRows {
		exec(r.sql, r.args...)
	}
	for _, m := range fxMsgs {
		ts := fxT + int64(m[5].(int))*1000
		exec("insert into message values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", m[0], m[1], m[2], m[3], m[4], ts, ts, m[6], m[7], m[8], m[0])
	}
	for _, r := range fxSide {
		exec(r.sql, r.args...)
	}
	for _, f := range fxFiles {
		p := filepath.Join(dir, filepath.FromSlash(f))
		os.MkdirAll(filepath.Dir(p), 0o755)
		os.WriteFile(p, []byte("stub"), 0o644)
	}
}
