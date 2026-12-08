package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

type fxEvent struct {
	Event string         `json:"event"`
	Data  map[string]any `json:"data"`
}

func runFixture(t *testing.T, args ...string) ([]fxEvent, string, string) {
	t.Helper()
	dir := t.TempDir()
	makeFixture(t, dir)
	o, err := parseImportFlags(append([]string{"--from", dir, "--number", fxOwn}, args...))
	if err != nil {
		t.Fatal(err)
	}
	var buf bytes.Buffer
	im := &importer{out: bufio.NewWriter(&buf), opts: o, counts: map[string]int{}}
	if err := im.run(); err != nil {
		t.Fatal(err)
	}
	im.out.Flush()
	var out []fxEvent
	for _, line := range strings.Split(strings.TrimSpace(buf.String()), "\n") {
		var e fxEvent
		if err := json.Unmarshal([]byte(line), &e); err != nil {
			t.Fatalf("bad line %q: %v", line, err)
		}
		out = append(out, e)
	}
	return out, buf.String(), dir
}

func msg(t *testing.T, evs []fxEvent, id string) map[string]any {
	t.Helper()
	for _, e := range evs {
		if e.Event == "message" && e.Data["id"] == id {
			return e.Data
		}
	}
	t.Fatalf("no message %s", id)
	return nil
}

func dig(m map[string]any, path ...string) any {
	var cur any = m
	for _, p := range path {
		mm, ok := cur.(map[string]any)
		if !ok {
			return nil
		}
		cur = mm[p]
	}
	return cur
}

func eq(t *testing.T, what string, want, got any) {
	t.Helper()
	if want != got {
		t.Errorf("%s: want %v, got %v", what, want, got)
	}
}

func TestImportChatsAreNamedByPhoneNumber(t *testing.T) {
	evs, _, _ := runFixture(t)
	chats := map[string]int{}
	for _, e := range evs {
		if e.Event == "chat" {
			chats[e.Data["jid"].(string)]++
		}
	}
	eq(t, "both chat rows of one person are one chat", 2, chats[fxAsha])
	eq(t, "a linked-device id the backup cannot map stays", 1, chats[fxMeeraLid])
	eq(t, "group archived", true, func() any {
		for _, e := range evs {
			if e.Event == "chat" && e.Data["jid"] == fxGroup {
				return e.Data["archived"]
			}
		}
		return nil
	}())
	eq(t, "every message of the person under the number", fxAsha, msg(t, evs, "A12")["chat"])
	eq(t, "a chat of system lines only is a chat only because it is labelled", 1, chats[fxQuiet])
	var quiet any
	for _, e := range evs {
		if e.Event == "chat" && e.Data["jid"] == fxQuiet {
			quiet = e.Data["labels"]
		}
	}
	eq(t, "its label", "Follow up", quiet)
}

func TestImportContentKinds(t *testing.T) {
	evs, _, _ := runFixture(t)
	eq(t, "reply quotes", "A1", dig(msg(t, evs, "A2"), "body", "extendedTextMessage", "contextInfo", "stanzaID"))
	eq(t, "quote participant is the other side", fxAsha, dig(msg(t, evs, "A2"), "body", "extendedTextMessage", "contextInfo", "participant"))
	eq(t, "own messages carry the own number", fxOwn+"@s.whatsapp.net", msg(t, evs, "A2")["sender"])
	a3 := msg(t, evs, "A3")
	eq(t, "caption", "the view", dig(a3, "body", "imageMessage", "caption"))
	eq(t, "forwarded", true, dig(a3, "body", "imageMessage", "contextInfo", "isForwarded"))
	eq(t, "forward score", 3.0, dig(a3, "body", "imageMessage", "contextInfo", "forwardingScore"))
	eq(t, "image file found", true, strings.HasSuffix(dig(a3, "media", "importFrom").(string), "IMG-20251206-WA0001.jpg"))
	a4 := msg(t, evs, "A4")
	eq(t, "voice note", true, dig(a4, "body", "audioMessage", "PTT"))
	eq(t, "voice seconds", 7.0, dig(a4, "media", "seconds"))
	a5 := msg(t, evs, "A5")
	eq(t, "a file Drive gave an extension is still found", true, strings.HasSuffix(dig(a5, "media", "importFrom").(string), "DOC-20251206-WA0003.pdf"))
	eq(t, "document name", "menu.pdf", dig(a5, "media", "filename"))
	a8 := msg(t, evs, "A8")
	eq(t, "a file not in the backup is expired", true, dig(a8, "media", "expired"))
	eq(t, "and has nothing to import", nil, dig(a8, "media", "importFrom"))
	eq(t, "sticker", true, dig(msg(t, evs, "A12"), "body", "stickerMessage", "isAnimated"))
	eq(t, "contact card", "Dev", dig(msg(t, evs, "R1"), "body", "contactMessage", "displayName"))
	eq(t, "location", "Station", dig(msg(t, evs, "R2"), "body", "locationMessage", "name"))
	g2 := msg(t, evs, "G2")
	eq(t, "poll", "poll", g2["type"])
	eq(t, "poll question", "Which day?", g2["text"])
	eq(t, "poll options", 2, len(dig(g2, "body", "pollCreationMessage", "options").([]any)))
	eq(t, "every message is marked imported", "import", a3["source"])
}

func TestImportGroupSenders(t *testing.T) {
	evs, _, _ := runFixture(t)
	g1 := msg(t, evs, "G1")
	eq(t, "sender as the group addresses it", fxAshaLid, g1["sender"])
	eq(t, "with the phone number beside it", fxAsha, g1["senderPn"])
	eq(t, "isGroup", true, g1["isGroup"])
}

func TestImportEditsDeletesAndReactionsAreOps(t *testing.T) {
	evs, _, _ := runFixture(t)
	a6 := msg(t, evs, "A6")
	eq(t, "a deleted message keeps its place without content", "", a6["text"])
	del := msg(t, evs, deletedPrefix+"A6")
	eq(t, "delete op", "REVOKE", dig(del, "body", "protocolMessage", "type"))
	eq(t, "delete op names its target", "A6", dig(del, "body", "protocolMessage", "key", "ID"))
	eq(t, "deleted by its sender", fxAsha, del["sender"])
	adm := msg(t, evs, deletedPrefix+"G3")
	eq(t, "deleted by an admin", fxAsha, adm["sender"])
	eq(t, "not by me", false, adm["fromMe"])
	a7 := msg(t, evs, "A7")
	eq(t, "the text as it reads now", "See you at ten", a7["text"])
	eq(t, "starred", true, a7["starred"])
	ed := msg(t, evs, editedPrefix+"A7")
	eq(t, "edit op", "MESSAGE_EDIT", dig(ed, "body", "protocolMessage", "type"))
	eq(t, "edit text", "See you at ten", dig(ed, "body", "protocolMessage", "editedMessage", "conversation"))
	x1 := msg(t, evs, "X1")
	eq(t, "reaction", "reaction", x1["type"])
	eq(t, "reaction emoji", "👍", x1["text"])
	eq(t, "reaction target", "G1", dig(x1, "body", "reactionMessage", "key", "ID"))
	eq(t, "reaction target author in a group", fxAshaLid, dig(x1, "body", "reactionMessage", "key", "participant"))
	eq(t, "my reaction", true, msg(t, evs, "X2")["fromMe"])
	eq(t, "a reaction in a chat of two", fxAsha, msg(t, evs, "X3")["chat"])
}

func TestImportCallsAndSkips(t *testing.T) {
	evs, _, _ := runFixture(t)
	term := msg(t, evs, "call-CALL1-terminate")
	eq(t, "answered call lasts its duration", float64((fxT+700000)/1000+65), term["ts"])
	msg(t, evs, "call-CALL1-accept")
	eq(t, "video call from the log alone", "video call offer", msg(t, evs, "call-CALL2-offer")["text"])
	eq(t, "a call with no log entry says so", "call", msg(t, evs, "R3")["type"])
	done := evs[len(evs)-1]
	eq(t, "last event", "import.done", done.Event)
	counts := done.Data["counts"].(map[string]any)
	eq(t, "system rows skipped", 2.0, counts["skippedSystem"])
	eq(t, "empty unknown rows skipped", 1.0, counts["skippedType87"])
	eq(t, "calls", 2.0, counts["calls"])
	for _, e := range evs {
		if e.Event == "message" && (e.Data["id"] == "A9" || e.Data["id"] == "A10" || e.Data["id"] == "A11") {
			t.Errorf("%v should not be a message", e.Data["id"])
		}
	}
}

func TestImportSinceAndRefusals(t *testing.T) {
	evs, _, _ := runFixture(t, "--since", "1765000500")
	for _, e := range evs {
		if e.Event == "message" && e.Data["id"] == "A1" {
			t.Errorf("--since let an older message through")
		}
	}
	msg(t, evs, "A12")
	dir := t.TempDir()
	os.MkdirAll(filepath.Join(dir, "db", "encrypted-original"), 0o755)
	os.WriteFile(filepath.Join(dir, "db", "encrypted-original", "msgstore.db.crypt15"), []byte("x"), 0o644)
	if _, err := parseImportFlags([]string{"--from", dir}); err == nil || !strings.Contains(err.Error(), "decrypt") {
		t.Errorf("an encrypted backup must be refused by name, got %v", err)
	}
}

// TestImportGolden writes the fixture's events, with the media folder as @MEDIA@, for the app's own
// test of filing them (daemon BackupImportTest): the two sides agree on the shape by reading one file.
func TestImportGolden(t *testing.T) {
	_, raw, dir := runFixture(t)
	esc, _ := json.Marshal(dir)
	raw = strings.ReplaceAll(raw, strings.Trim(string(esc), `"`), "@MEDIA@")
	if err := os.WriteFile(filepath.Join("testdata", "import-android.ndjson"), []byte(raw), 0o644); err != nil {
		t.Fatal(err)
	}
}
