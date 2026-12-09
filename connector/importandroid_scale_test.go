package main

import (
	"database/sql"
	"fmt"
	"math"
	"math/rand"
	"os"
	"path/filepath"
	"testing"
)

// TestMakeLargeBackup writes a large made-up backup for timing the import and the app on it: set
// WFX_SCALE_DIR to an empty folder. 40,000 chats, 500,000 messages, 15,000 named contacts, labels, a few
// attachments. Every number is an invented 555 one.
func TestMakeLargeBackup(t *testing.T) {
	dir := os.Getenv("WFX_SCALE_DIR")
	if dir == "" {
		t.Skip("set WFX_SCALE_DIR")
	}
	const chats, messages, contacts, big, groups = 40000, 500000, 15000, 30000, 800
	os.MkdirAll(filepath.Join(dir, "db"), 0o755)
	db, err := sql.Open("sqlite3", "file:"+filepath.ToSlash(filepath.Join(dir, "db", "msgstore.db"))+"?_pragma=synchronous(off)&_pragma=journal_mode(memory)")
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	db.SetMaxOpenConns(1)
	exec := func(q string, args ...any) {
		if _, err := db.Exec(q, args...); err != nil {
			t.Fatalf("%s: %v", q, err)
		}
	}
	for _, s := range fxSchema {
		exec(s)
	}
	exec("begin")
	for i := 1; i <= chats; i++ {
		user, server := fmt.Sprintf("1555%07d", i), "s.whatsapp.net"
		var subject any
		if i%(chats/groups) == 0 {
			user, server, subject = fmt.Sprintf("1203630%011d", i), "g.us", fmt.Sprintf("Group %d", i)
		}
		exec("insert into jid (_id, user, server, raw_string) values (?, ?, ?, ?)", i, user, server, user+"@"+server)
		exec("insert into chat values (?, ?, 0, ?, 0)", i, i, subject)
		if i <= contacts {
			exec("insert into jid (_id, user, server, raw_string) values (?, ?, 'lid', ?)", chats+i, fmt.Sprintf("9%013d", i), fmt.Sprintf("9%013d@lid", i))
			exec("insert into jid_map values (?, ?, ?)", chats+i, i, i)
			exec("insert into lid_display_name values (?, ?, null)", chats+i, fmt.Sprintf("Person %c%d", 'A'+i%26, i))
		}
	}
	for i, n := range []string{"New customer", "Pending payment", "Follow up", "Paid"} {
		exec("insert into labels values (?, ?, 0)", i+1, n)
	}
	for i := 1; i <= 2000; i++ {
		exec("insert into labeled_jid values (?, ?, ?)", i, 1+i%4, i*7%chats+1)
	}
	words := []string{"hello", "thanks", "payment", "tomorrow", "meeting", "photo", "address", "please", "today", "order", "delivery", "morning", "class", "video", "link"}
	r := rand.New(rand.NewSource(7))
	insert, err := db.Prepare("insert into message values (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)")
	if err != nil {
		t.Fatal(err)
	}
	const start = int64(1700000000000)
	for m := 1; m <= messages; m++ {
		// every chat has one message; chat 1 is very busy, as is group 50; the rest are skewed to low numbers
		c := m
		switch {
		case m <= chats:
		case m <= chats+big:
			c = 1
		case m <= chats+2*big:
			c = chats / groups
		default:
			c = 1 + int(float64(chats-1)*math.Pow(r.Float64(), 3))
		}
		text := fmt.Sprintf("%s %s %s %d", words[r.Intn(len(words))], words[r.Intn(len(words))], words[r.Intn(len(words))], m)
		if m%100000 == 0 {
			text += " zebracrossing"
		}
		typ := 0
		if m%10 == 0 {
			typ = 1
		}
		var sender any
		if c%(chats/groups) == 0 {
			sender = 1 + r.Intn(500)
		}
		ts := start + int64(m)*60000
		if _, err := insert.Exec(m, c, m%3 == 0, fmt.Sprintf("K%d", m), sender, ts, ts, typ, text, m); err != nil {
			t.Fatal(err)
		}
		if typ == 1 {
			path := fmt.Sprintf("Media/WhatsApp Business Images/IMG-%d.jpg", m)
			exec("insert into message_media (message_row_id, file_path, mime_type, file_size) values (?, ?, 'image/jpeg', 4)", m, path)
			if m%250 == 0 {
				p := filepath.Join(dir, filepath.FromSlash(path))
				os.MkdirAll(filepath.Dir(p), 0o755)
				os.WriteFile(p, []byte("stub"), 0o644)
			}
		}
	}
	exec("commit")
}

// TestMakeFixtureForCI writes the small made-up backup of the other tests to WFX_FIXTURE_DIR, for the Mac runner's import check.
func TestMakeFixtureForCI(t *testing.T) {
	dir := os.Getenv("WFX_FIXTURE_DIR")
	if dir == "" {
		t.Skip("set WFX_FIXTURE_DIR")
	}
	makeFixture(t, dir)
}
