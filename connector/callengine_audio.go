package main

import (
	"crypto/rand"
	"crypto/subtle"
	"encoding/binary"
	"encoding/hex"
	"fmt"
	"io"
	"net"
	"sync"
	"sync/atomic"
	"time"

	"github.com/purpshell/meowcaller"
)

/*
The audio of one call, between this connector and the daemon, which owns the sound devices.

Protocol: the daemon connects to 127.0.0.1:<audioPort> (from the call.accept / call.place reply), sends the
one-time audioToken (64 hex characters) and a newline, and from then on both directions carry bare frames of
frameBytes: 960 samples of signed 16-bit little-endian mono PCM at 16 kHz, 60 ms each. Daemon to connector is
the microphone, already silenced while muted; connector to daemon is the other side, decoded. One connection
per call; the first wrong token closes that connection and waits for the next, and the listener goes when
the call ends.

Why a socket and not the JSON pipe: the pipe also carries history sync, whose single lines run to megabytes,
and a 60 ms frame stuck behind one of those is a gap in the call. 32 KB/s each way also has no business
going through JSON and base64.

Nothing here may block meowcaller's media loop: it pulls a microphone frame every 60 ms (ReadFrame) and hands
over each decoded frame (WriteFrame) inline. Both sides therefore go through small queues, and a full queue
drops a frame instead of waiting.
*/

const (
	frameBytes   = meowcaller.FrameSamples * 2
	micQueue     = 4 // 240 ms: deeper only adds delay
	micHold      = 2 // 120 ms: what is held before the first frame goes out, so that one coming late is no silence
	speakerQueue = 8
	connectLimit = 3 * time.Minute // a placed call may ring for a minute before the daemon wants its audio
)

type audioBridge struct {
	ln    net.Listener
	token string
	muted *atomic.Bool

	mic  chan []float32
	out  chan []byte
	done chan struct{}
	once sync.Once

	onAudio func() // the other side's first decoded frame: the call really connects
	heard   sync.Once
	heardAt atomic.Int64 // unix nanoseconds of the other side's last decoded frame (or of heardNow)

	primed bool        // micHold frames were held once; the media loop's alone
	pulled atomic.Bool // the same, for the socket side

	silences, micDropped, outDropped atomic.Int64 // since the call began, for soundLine

	mu      sync.Mutex
	pending []float32
}

func newAudioBridge(muted *atomic.Bool, onAudio func()) (*audioBridge, error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return nil, err
	}
	var raw [32]byte
	if _, err := rand.Read(raw[:]); err != nil {
		ln.Close()
		return nil, err
	}
	b := &audioBridge{ln: ln, token: hex.EncodeToString(raw[:]), muted: muted, onAudio: onAudio,
		mic: make(chan []float32, micQueue), out: make(chan []byte, speakerQueue), done: make(chan struct{})}
	go b.accept()
	return b, nil
}

func (b *audioBridge) port() int { return b.ln.Addr().(*net.TCPAddr).Port }

// The silence watch (callengine.go): how long the other side has been quiet.
func (b *audioBridge) heardNow() { b.heardAt.Store(time.Now().UnixNano()) }

func (b *audioBridge) quietFor() time.Duration {
	return time.Duration(time.Now().UnixNano() - b.heardAt.Load())
}

func (b *audioBridge) close() {
	b.once.Do(func() {
		close(b.done)
		b.ln.Close()
	})
}

func (b *audioBridge) accept() {
	if tl, ok := b.ln.(*net.TCPListener); ok {
		_ = tl.SetDeadline(time.Now().Add(connectLimit))
	}
	for {
		c, err := b.ln.Accept()
		if err != nil {
			return
		}
		if b.admit(c) {
			b.ln.Close()
			b.serve(c)
			return
		}
		c.Close()
	}
}

func (b *audioBridge) admit(c net.Conn) bool {
	_ = c.SetReadDeadline(time.Now().Add(5 * time.Second))
	got := make([]byte, len(b.token)+1)
	if _, err := io.ReadFull(c, got); err != nil || got[len(b.token)] != '\n' {
		return false
	}
	_ = c.SetReadDeadline(time.Time{})
	return subtle.ConstantTimeCompare(got[:len(b.token)], []byte(b.token)) == 1
}

func (b *audioBridge) serve(c net.Conn) {
	go func() {
		<-b.done
		c.Close()
	}()
	go b.readMic(c)
	for {
		select {
		case f := <-b.out:
			if _, err := c.Write(f); err != nil {
				return
			}
		case <-b.done:
			return
		}
	}
}

func (b *audioBridge) readMic(c net.Conn) {
	buf := make([]byte, frameBytes)
	for {
		if _, err := io.ReadFull(c, buf); err != nil {
			return
		}
		f := make([]float32, meowcaller.FrameSamples)
		for i := range f {
			f[i] = float32(int16(binary.LittleEndian.Uint16(buf[2*i:]))) / 32768.0
		}
		if !offer(b.mic, f) && b.pulled.Load() {
			b.micDropped.Add(1)
		}
	}
}

// The newest frame wins: when the queue is full the oldest goes, so a clock drift between the
// microphone and the media loop costs one dropped frame, not a growing delay. False: a frame was dropped.
func offer[T any](q chan T, v T) bool {
	select {
	case q <- v:
		return true
	default:
	}
	select {
	case <-q:
	default:
	}
	select {
	case q <- v:
	default:
	}
	return false
}

// What meowcaller's Player pulls every 60 ms, by its own clock. nil means "send silence" there, and is what comes
// back while the call is muted, and when the daemon has nothing queued. The two clocks never meet exactly, so with
// nothing in hand every frame a moment late was 60 ms of silence in the middle of speech: micHold frames are held
// before the first goes out. A frame later than that is silence still, and leaves one more in hand from then on.
type micSource struct{ b *audioBridge }

func (s micSource) ReadFrame() ([]float32, error) {
	if !s.b.primed {
		if len(s.b.mic) < micHold {
			return nil, nil
		}
		for len(s.b.mic) > micHold { // it filled while nobody pulled (a placed call that rang): that would be delay
			<-s.b.mic
		}
		s.b.primed = true
		s.b.pulled.Store(true)
	}
	select {
	case f := <-s.b.mic:
		if s.b.muted.Load() {
			return nil, nil
		}
		return f, nil
	default:
		s.b.silences.Add(1)
		return nil, nil
	}
}

func (s micSource) Close() error { return nil }

// What meowcaller hands the other side's decoded audio to. Its frames are not always 960 samples
// (the playout buffer pads lost packets to their real length), so they are re-cut here.
type remoteSink struct{ b *audioBridge }

func (s remoteSink) WriteFrame(frame []float32) error {
	b := s.b
	b.heardNow()
	if b.onAudio != nil {
		b.heard.Do(func() { go b.onAudio() })
	}
	b.mu.Lock()
	defer b.mu.Unlock()
	b.pending = append(b.pending, frame...)
	for len(b.pending) >= meowcaller.FrameSamples {
		if !offer(b.out, pcm16(b.pending[:meowcaller.FrameSamples])) {
			b.outDropped.Add(1)
		}
		b.pending = b.pending[meowcaller.FrameSamples:]
	}
	if len(b.pending) == 0 {
		b.pending = nil
	}
	return nil
}

func (s remoteSink) Close() error {
	s.b.close()
	return nil
}

func pcm16(f []float32) []byte {
	out := make([]byte, len(f)*2)
	for i, v := range f {
		x := v * 32768
		if x > 32767 {
			x = 32767
		} else if x < -32768 {
			x = -32768
		}
		binary.LittleEndian.PutUint16(out[2*i:], uint16(int16(x)))
	}
	return out
}

// How often the daemon is told soundLine; its own sound-check line in the log carries the last one it heard.
const soundEvery = 5 * time.Second

// What the connector and the network did to the sound so far, in the words of the log line.
func (b *audioBridge) soundLine(n meowcaller.AudioStats) string {
	return fmt.Sprintf("connector sent %d silences for want of a microphone frame, dropped %d microphone and %d speaker frames; "+
		"network %d voice packets, %d lost, %d late, %d doubled, %d buffer restarts, %d pauses over 2 s",
		b.silences.Load(), b.micDropped.Load(), b.outDropped.Load(), n.Received, n.Lost, n.Late, n.Doubled, n.Restarts, n.Pauses)
}

// Tells the daemon soundLine while the call lasts, and logs the last one when its audio closes.
func (e *callEngine) reportSound(lc *liveCall) {
	b := lc.audio
	if b == nil {
		return
	}
	go func() {
		t := time.NewTicker(soundEvery)
		defer t.Stop()
		for {
			select {
			case <-b.done:
				logf("calls: %s sound in all: %s", lc.call.ID(), b.soundLine(lc.call.AudioStats()))
				return
			case <-t.C:
				e.refresh(lc, map[string]any{"sound": b.soundLine(lc.call.AudioStats())})
			}
		}
	}()
}

// meowcaller names a dead media connection "media_lost"; the call window shows the reason to a person.
func endWords(reason string) string {
	if reason == "media_lost" {
		return "the connection was lost"
	}
	return reason
}
