package main

import (
	"bytes"
	"encoding/binary"
	"io"
	"os"

	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

// addVoiceMeta fills in what a WhatsApp client shows on an audio bubble: the length (as given, else read from an Ogg Opus file) and,
// for a voice note, the 64 loudness values drawn as its bars. A voice note in Ogg also names its codec in the mimetype, as WhatsApp's own
// clients send it.
func addVoiceMeta(am *waE2E.AudioMessage, kind, path string, seconds uint32, waveform []byte) {
	if seconds == 0 {
		seconds = oggOpusSeconds(path)
	}
	if seconds > 0 {
		am.Seconds = proto.Uint32(seconds)
	}
	if kind == "voice" && len(waveform) > 0 {
		am.Waveform = waveform
	}
	if kind == "voice" && am.GetMimetype() == "audio/ogg" {
		am.Mimetype = proto.String("audio/ogg; codecs=opus")
	}
}

// oggOpusSeconds is the length of an Ogg Opus file in whole seconds (rounded, at least 1, as the app rounds it): the granule position of its last page (48 kHz samples)
// less the pre-skip in its OpusHead. 0 when the file is not Ogg Opus or cannot be read.
func oggOpusSeconds(path string) uint32 {
	f, err := os.Open(path)
	if err != nil {
		return 0
	}
	defer f.Close()
	head := make([]byte, 512)
	n, _ := io.ReadFull(f, head)
	head = head[:n]
	at := bytes.Index(head, []byte("OpusHead"))
	if !bytes.HasPrefix(head, []byte("OggS")) || at < 0 || at+12 > len(head) {
		return 0
	}
	preSkip := int64(binary.LittleEndian.Uint16(head[at+10:]))
	info, err := f.Stat()
	if err != nil {
		return 0
	}
	from := max(0, info.Size()-65536)
	tail := make([]byte, info.Size()-from)
	if _, err := f.ReadAt(tail, from); err != nil && err != io.EOF {
		return 0
	}
	// the last page header: "OggS", stream structure version 0, then the granule position (audio bytes can spell "OggS" too)
	for last := bytes.LastIndex(tail, []byte("OggS")); last >= 0; last = bytes.LastIndex(tail[:last], []byte("OggS")) {
		if last+14 > len(tail) || tail[last+4] != 0 {
			continue
		}
		samples := int64(binary.LittleEndian.Uint64(tail[last+6:])) - preSkip
		if samples <= 0 {
			return 0
		}
		return uint32(max(1, (samples+24000)/48000))
	}
	return 0
}
