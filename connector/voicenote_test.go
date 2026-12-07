package main

import (
	"encoding/base64"
	"encoding/binary"
	"encoding/json"
	"os"
	"path/filepath"
	"testing"

	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

// oggPage is one Ogg page holding one packet (no CRC: oggOpusSeconds does not check it).
func oggPage(flags byte, granule uint64, packet []byte) []byte {
	p := []byte("OggS")
	p = append(p, 0, flags)
	p = binary.LittleEndian.AppendUint64(p, granule)
	p = append(p, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0) // serial, sequence, checksum
	p = append(p, 1, byte(len(packet)))
	return append(p, packet...)
}

func opusFile(t *testing.T, preSkip uint16, lastGranule uint64) string {
	head := append([]byte("OpusHead"), 1, 1)
	head = binary.LittleEndian.AppendUint16(head, preSkip)
	head = append(head, 0x80, 0x3e, 0, 0, 0, 0, 0)
	data := oggPage(2, 0, head)
	data = append(data, oggPage(0, 0, []byte("OpusTags\x00\x00\x00\x00\x00\x00\x00\x00"))...)
	data = append(data, oggPage(0, 312+48000, []byte{0xfc, 1, 2, 3})...)
	// the last packet's bytes happen to spell "OggS": not a page (no version 0 after it), so the real header before it counts
	data = append(data, oggPage(4, lastGranule, []byte("\xfcOggS\x07\x01\x02\x03\x04\x05\x06\x07\x08\x09\x0a"))...)
	path := filepath.Join(t.TempDir(), "note.ogg")
	if err := os.WriteFile(path, data, 0o600); err != nil {
		t.Fatal(err)
	}
	return path
}

func TestOggOpusSeconds(t *testing.T) {
	if got := oggOpusSeconds(opusFile(t, 312, 312+48000*5/2)); got != 3 {
		t.Fatalf("2.5 s rounds up to 3, got %d", got)
	}
	if got := oggOpusSeconds(opusFile(t, 312, 312+48000*4)); got != 4 {
		t.Fatalf("exactly 4 s, got %d", got)
	}
	notOgg := filepath.Join(t.TempDir(), "x.mp3")
	_ = os.WriteFile(notOgg, []byte("ID3 not an ogg file at all"), 0o600)
	if got := oggOpusSeconds(notOgg); got != 0 {
		t.Fatalf("not Ogg: want 0, got %d", got)
	}
}

func TestVoiceArgsFromTheApp(t *testing.T) {
	wave := make([]byte, 64)
	for i := range wave {
		wave[i] = byte(i * 100 / 63)
	}
	raw := `{"chat":"1@s.whatsapp.net","path":"p.ogg","as":"voice","seconds":7,"waveform":"` + base64.StdEncoding.EncodeToString(wave) + `"}`
	var a sendMediaArgs
	if err := json.Unmarshal([]byte(raw), &a); err != nil {
		t.Fatal(err)
	}
	if a.Seconds != 7 || len(a.Waveform) != 64 || a.Waveform[63] != 100 {
		t.Fatalf("seconds %d, waveform %v", a.Seconds, a.Waveform)
	}
	am := &waE2E.AudioMessage{Mimetype: proto.String("audio/ogg"), PTT: proto.Bool(true)}
	addVoiceMeta(am, "voice", "p.ogg", a.Seconds, a.Waveform)
	if am.GetSeconds() != 7 || len(am.GetWaveform()) != 64 || am.GetMimetype() != "audio/ogg; codecs=opus" || !am.GetPTT() {
		t.Fatalf("voice note: %v", am)
	}
}

func TestAudioFileGetsItsLengthOnly(t *testing.T) {
	am := &waE2E.AudioMessage{Mimetype: proto.String("audio/ogg"), PTT: proto.Bool(false)}
	addVoiceMeta(am, "audio", opusFile(t, 312, 312+48000*9), 0, []byte{1, 2, 3})
	if am.GetSeconds() != 9 || am.Waveform != nil || am.GetMimetype() != "audio/ogg" {
		t.Fatalf("audio: %v", am)
	}
}
