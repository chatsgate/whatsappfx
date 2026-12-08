package main

import (
	"bufio"
	"database/sql"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"
)

/*
import-android reads a decrypted Android WhatsApp or WhatsApp Business backup (msgstore.db, and wa.db
and the Media folder when they are there) and writes what it holds to stdout as the events a live
connector emits: contact, chat and message, each message with source "import". It opens no session
store, needs no key and makes no network connection; the app reads the events and files them like a
history sync.

Messages come out grouped by chat (oldest first within a chat), each chat's reactions, edits and
deletes right after its messages, so the reader can write one chat's journal in one go.
*/

type importOpts struct {
	msgstore, waDB, mediaBase string
	sinceMs                   int64
	own                       string
}

type importer struct {
	db, wa *sql.DB
	out    *bufio.Writer
	media  *mediaFinder
	opts   importOpts
	own    string
	tables map[string]bool
	jids   map[int64]jidRow
	lidPn  map[int64]int64
	counts map[string]int
	extras sideTables
	rows   int64
	// the record of the chat being read, until its first message is written
	pendingChat  map[string]any
	labels       map[string][]string
	labelWritten map[string]bool
}

type jidRow struct{ user, server, raw string }

func runImport(args []string) int {
	o, err := parseImportFlags(args)
	if err != nil {
		logf("import-android: %v", err)
		return 2
	}
	out := bufio.NewWriterSize(os.Stdout, 1<<20)
	defer out.Flush()
	im := &importer{out: out, opts: o, counts: map[string]int{}}
	if err := im.runSafely(); err != nil {
		im.emit("import.error", map[string]any{"error": err.Error()})
		logf("import-android: %v", err)
		return 1
	}
	return 0
}

func parseImportFlags(args []string) (importOpts, error) {
	fs := flag.NewFlagSet("import-android", flag.ContinueOnError)
	from := fs.String("from", "", "the backup: a folder holding msgstore.db (or db/ or Databases/ with it), or msgstore.db itself")
	wa := fs.String("wa", "", "wa.db (contact names); default: next to msgstore.db")
	media := fs.String("media", "", "the folder that holds the Media folder; default: found next to the database")
	since := fs.String("since", "", "only messages from this day on (YYYY-MM-DD) or unix seconds")
	own := fs.String("number", "", "the backup's own phone number, digits, when known")
	if err := fs.Parse(args); err != nil {
		return importOpts{}, err
	}
	if *from == "" {
		return importOpts{}, errors.New("--from is required")
	}
	store, err := findMsgstore(*from)
	if err != nil {
		return importOpts{}, err
	}
	o := importOpts{msgstore: store, waDB: *wa, mediaBase: *media, own: digitsOnly(*own)}
	if o.waDB == "" {
		if p := filepath.Join(filepath.Dir(store), "wa.db"); fileExists(p) {
			o.waDB = p
		}
	}
	if o.mediaBase == "" {
		o.mediaBase = findMediaBase(*from, store)
	}
	if o.sinceMs, err = parseSince(*since); err != nil {
		return importOpts{}, err
	}
	return o, nil
}

// findMsgstore accepts the database itself or a folder of the usual layouts, and refuses an encrypted
// backup by name, since the key is the one thing that cannot be found here.
func findMsgstore(from string) (string, error) {
	st, err := os.Stat(from)
	if err != nil {
		return "", err
	}
	if !st.IsDir() {
		return checkPlain(from)
	}
	for _, rel := range []string{"msgstore.db", "db/msgstore.db", "Databases/msgstore.db", "databases/msgstore.db"} {
		if p := filepath.Join(from, filepath.FromSlash(rel)); fileExists(p) {
			return checkPlain(p)
		}
	}
	for _, rel := range []string{"msgstore.db.crypt15", "db/encrypted-original/msgstore.db.crypt15", "Databases/msgstore.db.crypt15", "msgstore.db.crypt14"} {
		if fileExists(filepath.Join(from, filepath.FromSlash(rel))) {
			return "", errors.New("only an encrypted backup (msgstore.db.crypt14/15) is here: decrypt it first with the backup's 64-digit key; this importer reads the decrypted msgstore.db")
		}
	}
	return "", fmt.Errorf("no msgstore.db in %s (looked in it, db/ and Databases/)", from)
}

func checkPlain(p string) (string, error) {
	f, err := os.Open(p)
	if err != nil {
		return "", err
	}
	defer f.Close()
	head := make([]byte, 16)
	if _, err := f.Read(head); err != nil || string(head) != "SQLite format 3\x00" {
		return "", fmt.Errorf("%s is not a plain SQLite database (an encrypted backup has to be decrypted first)", filepath.Base(p))
	}
	return p, nil
}

func findMediaBase(from, store string) string {
	for _, c := range []string{from, filepath.Dir(store), filepath.Dir(filepath.Dir(store))} {
		if st, err := os.Stat(filepath.Join(c, "Media")); err == nil && st.IsDir() {
			return c
		}
	}
	return ""
}

func parseSince(s string) (int64, error) {
	if s == "" {
		return 0, nil
	}
	if t, err := time.Parse("2006-01-02", s); err == nil {
		return t.UnixMilli(), nil
	}
	var secs int64
	if _, err := fmt.Sscanf(s, "%d", &secs); err != nil {
		return 0, fmt.Errorf("--since wants YYYY-MM-DD or unix seconds, got %q", s)
	}
	return secs * 1000, nil
}

// runSafely: the SQLite driver panics on running out of memory, which must still end as an error event.
func (im *importer) runSafely() (err error) {
	defer func() {
		if p := recover(); p != nil {
			err = fmt.Errorf("the reader stopped: %v", p)
		}
	}()
	return im.run()
}

func (im *importer) run() error {
	var err error
	if im.db, err = openReadOnly(im.opts.msgstore); err != nil {
		return err
	}
	defer im.db.Close()
	if err := im.loadTables(); err != nil {
		return err
	}
	if im.opts.waDB != "" {
		if im.wa, err = openReadOnly(im.opts.waDB); err != nil {
			logf("wa.db not opened, no contact names from it: %v", err)
			im.wa = nil
		} else {
			defer im.wa.Close()
		}
	}
	im.media = newMediaFinder(im.opts.mediaBase)
	if im.opts.own != "" {
		im.own = im.opts.own + "@s.whatsapp.net"
	}
	if err := im.loadJids(); err != nil {
		return err
	}
	if err := im.loadSides(); err != nil {
		return err
	}
	if err := im.meta(); err != nil {
		return err
	}
	im.loadLabels()
	im.labelWritten = map[string]bool{}
	im.contacts()
	if err := im.chats(); err != nil {
		return err
	}
	im.leftoverCalls()
	im.leftoverLabels()
	im.emit("import.progress", map[string]any{"rows": im.rows})
	im.emit("import.done", map[string]any{"counts": im.counts, "rows": im.rows})
	return nil
}

// immutable=1: a backup never changes under us, and it may sit on a network or synced drive where
// SQLite's locking does not work.
func openReadOnly(path string) (*sql.DB, error) {
	abs, err := filepath.Abs(path)
	if err != nil {
		return nil, err
	}
	r := strings.NewReplacer("%", "%25", "?", "%3f", "#", "%23")
	// The sort by chat spills to temporary files rather than filling the driver's memory (256 MB per connection).
	db, err := sql.Open("sqlite3", "file:"+r.Replace(filepath.ToSlash(abs))+"?mode=ro&immutable=1&_pragma=cache_size(-32768)&_pragma=temp_store(file)")
	if err != nil {
		return nil, err
	}
	var n int
	if err := db.QueryRow("select count(*) from sqlite_master").Scan(&n); err != nil {
		db.Close()
		return nil, fmt.Errorf("%s does not open as SQLite: %w", filepath.Base(path), err)
	}
	return db, nil
}

func (im *importer) meta() error {
	if !im.tables["message"] {
		return errors.New("this database has no 'message' table: it is not a msgstore.db, or it is the older layout (table 'messages', before 2022), which this importer does not read")
	}
	var n int64
	var lo, hi sql.NullInt64
	err := im.db.QueryRow("select count(*), min(case when timestamp > 0 then timestamp end), max(timestamp) from message where timestamp >= ?", im.opts.sinceMs).Scan(&n, &lo, &hi)
	if err != nil {
		return err
	}
	var chats int64
	im.db.QueryRow("select count(distinct chat_row_id) from message where timestamp >= ?", im.opts.sinceMs).Scan(&chats)
	im.emit("import.meta", map[string]any{"format": "android-msgstore", "messages": n, "chats": chats,
		"from": lo.Int64 / 1000, "to": hi.Int64 / 1000, "media": im.opts.mediaBase != "", "contacts": im.wa != nil})
	return nil
}

func (im *importer) emit(name string, data any) {
	if name == "message" && im.pendingChat != nil {
		rec := im.pendingChat
		im.pendingChat = nil
		if _, ok := rec["labels"]; ok {
			im.labelWritten[rec["jid"].(string)] = true
		}
		im.emit("chat", rec)
		im.counts["chats"]++
	}
	b, err := json.Marshal(event{Event: name, Data: data})
	if err != nil {
		logf("marshal failed: %v", err)
		return
	}
	im.out.Write(b)
	im.out.WriteByte('\n')
	// the app shows the job's size and progress from these, so they go out at once rather than with the next megabyte
	if strings.HasPrefix(name, "import.") {
		im.out.Flush()
	}
}

func fileExists(p string) bool {
	st, err := os.Stat(p)
	return err == nil && !st.IsDir()
}

func digitsOnly(s string) string {
	var b strings.Builder
	for _, r := range s {
		if r >= '0' && r <= '9' {
			b.WriteRune(r)
		}
	}
	return b.String()
}
