package main

import (
	"crypto/rand"
	"crypto/subtle"
	"encoding/binary"
	"encoding/hex"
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
		offer(b.mic, f)
	}
}

// The newest frame wins: when the queue is full the oldest goes, so a clock drift between the
// microphone and the media loop costs one dropped frame, not a growing delay.
func offer[T any](q chan T, v T) {
	select {
	case q <- v:
		return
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
}

// What meowcaller's Player pulls every 60 ms. nil means "send silence" there, and is what comes back
// whenever the daemon has nothing queued or the call is muted.
type micSource struct{ b *audioBridge }

func (s micSource) ReadFrame() ([]float32, error) {
	select {
	case f := <-s.b.mic:
		if s.b.muted.Load() {
			return nil, nil
		}
		return f, nil
	default:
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
		offer(b.out, pcm16(b.pending[:meowcaller.FrameSamples]))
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
