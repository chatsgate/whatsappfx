package main

import (
	"strings"
	"testing"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/encoding/protojson"
	"google.golang.org/protobuf/proto"
)

// The body as the journal holds it (protojson, proto names), read back as the Java side passes it.
func body(t *testing.T, js string) *waE2E.Message {
	t.Helper()
	var m waE2E.Message
	if err := protojson.Unmarshal([]byte(js), &m); err != nil {
		t.Fatalf("bad test body: %v", err)
	}
	return &m
}

func TestForwardTextOfSomeoneElseIsMarkedOnce(t *testing.T) {
	out, kind, err := forwardContent(body(t, `{"conversation":"*Lunch* at one?"}`), false)
	if err != nil || kind != "text" {
		t.Fatalf("got %v %q", err, kind)
	}
	x := out.GetExtendedTextMessage()
	if x.GetText() != "*Lunch* at one?" || out.Conversation != nil {
		t.Fatalf("text not kept as extended text with its formatting: %v", out)
	}
	if !x.GetContextInfo().GetIsForwarded() || x.GetContextInfo().GetForwardingScore() != 1 {
		t.Fatalf("not marked forwarded once: %v", x.GetContextInfo())
	}
}

func TestOurOwnMessageGoesOutUnmarkedAndItsQuoteAndMentionsAreDropped(t *testing.T) {
	in := body(t, `{"extendedTextMessage":{"text":"yes @15550100001","contextInfo":{"stanzaID":"Q1","participant":"15550100001@s.whatsapp.net","quotedMessage":{"conversation":"lunch?"},"mentionedJID":["15550100001@s.whatsapp.net"]}}}`)
	out, _, err := forwardContent(in, true)
	if err != nil {
		t.Fatal(err)
	}
	if out.GetExtendedTextMessage().GetContextInfo() != nil {
		t.Fatalf("our own never-forwarded message must carry no context: %v", out.GetExtendedTextMessage().GetContextInfo())
	}
	if in.GetExtendedTextMessage().GetContextInfo().GetStanzaID() != "Q1" {
		t.Fatal("the original was changed")
	}
}

func TestTheScoreGrowsAndManyTimesFromFive(t *testing.T) {
	out, _, _ := forwardContent(body(t, `{"imageMessage":{"caption":"bill","mediaKey":"AQID","directPath":"/v/x","contextInfo":{"isForwarded":true,"forwardingScore":4}}}`), false)
	if out.GetImageMessage().GetContextInfo().GetForwardingScore() != 5 {
		t.Fatalf("score: %v", out.GetImageMessage().GetContextInfo())
	}
	if out.GetImageMessage().GetDirectPath() != "/v/x" || string(out.GetImageMessage().GetMediaKey()) != "\x01\x02\x03" || out.GetImageMessage().GetCaption() != "bill" {
		t.Fatalf("the attachment's keys and caption must be the original's (no upload): %v", out.GetImageMessage())
	}
	mine, _, _ := forwardContent(body(t, `{"documentMessage":{"fileName":"a.pdf","contextInfo":{"isForwarded":true,"forwardingScore":2}}}`), true)
	if mine.GetDocumentMessage().GetContextInfo().GetForwardingScore() != 2 || !mine.GetDocumentMessage().GetContextInfo().GetIsForwarded() {
		t.Fatalf("forwarding again what we forwarded keeps its score: %v", mine.GetDocumentMessage().GetContextInfo())
	}
}

func TestKindsWhatsAppForwardsAndRefuses(t *testing.T) {
	ok := map[string]string{
		`{"ephemeralMessage":{"message":{"conversation":"x"}}}`:                          "text",
		`{"videoMessage":{"seconds":3}}`:                                                 "video",
		`{"audioMessage":{"PTT":true,"seconds":4}}`:                                      "audio",
		`{"stickerMessage":{"mimetype":"image/webp"}}`:                                   "sticker",
		`{"documentWithCaptionMessage":{"message":{"documentMessage":{"caption":"c"}}}}`: "document",
		`{"contactMessage":{"displayName":"Asha","vcard":"BEGIN:VCARD"}}`:                "contact",
		`{"locationMessage":{"degreesLatitude":1.5,"degreesLongitude":2.5}}`:             "location",
	}
	for js, want := range ok {
		out, kind, err := forwardContent(body(t, js), false)
		if err != nil || kind != want {
			t.Fatalf("%s: %v %q", js, err, kind)
		}
		if d, _ := pickDownloadable(out); d == nil && (want == "video" || want == "audio" || want == "sticker" || want == "document") {
			t.Fatalf("%s lost its attachment", js)
		}
	}
	if out, _, _ := forwardContent(body(t, `{"audioMessage":{"PTT":true,"seconds":4,"waveform":"AAEC"}}`), false); !out.GetAudioMessage().GetPTT() || out.GetAudioMessage().GetSeconds() != 4 {
		t.Fatal("a voice note must stay a voice note with its length")
	}
	refused := map[string]string{
		`{"viewOnceMessageV2":{"message":{"imageMessage":{"viewOnce":true}}}}`: "view-once",
		`{"imageMessage":{"viewOnce":true}}`:                                   "view-once",
		`{"liveLocationMessage":{"degreesLatitude":1}}`:                        "live location",
		`{"protocolMessage":{"type":"REVOKE"}}`:                                "cannot be forwarded",
		`{"pollCreationMessage":{"name":"when?"}}`:                             "cannot be forwarded",
	}
	for js, why := range refused {
		_, _, err := forwardContent(body(t, js), false)
		if err == nil || !strings.Contains(err.Error(), why) {
			t.Fatalf("%s: want refusal %q, got %v", js, why, err)
		}
	}
}

func TestAReuploadReplacesTheKeysAndDropsWhatBelongedToTheOldFile(t *testing.T) {
	m, _, _ := forwardContent(body(t, `{"imageMessage":{"caption":"bill","width":640,"JPEGThumbnail":"AAEC","mediaKey":"AQID","directPath":"/old","scansSidecar":"AAEC","thumbnailDirectPath":"/oldthumb"}}`), false)
	up := whatsmeow.UploadResponse{URL: "https://x/new", DirectPath: "/new", MediaKey: []byte{9}, FileEncSHA256: []byte{8}, FileSHA256: []byte{7}, FileLength: 42}
	if err := applyUpload(m, up); err != nil {
		t.Fatal(err)
	}
	im := m.GetImageMessage()
	if im.GetDirectPath() != "/new" || im.GetFileLength() != 42 || im.GetMediaKey()[0] != 9 {
		t.Fatalf("keys not replaced: %v", im)
	}
	if im.GetCaption() != "bill" || im.GetWidth() != 640 || len(im.GetJPEGThumbnail()) == 0 {
		t.Fatal("caption, size and the small thumbnail are the original's")
	}
	if im.ScansSidecar != nil || im.ThumbnailDirectPath != nil {
		t.Fatal("what was derived from the old file must go")
	}
	if err := applyUpload(&waE2E.Message{Conversation: proto.String("x")}, up); err == nil {
		t.Fatal("text has nothing to upload into")
	}
}
