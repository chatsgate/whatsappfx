package meowcaller

import (
	"context"
	"fmt"
	"io"
	"math"
	"math/rand"
	"net"
	"os"
	"path/filepath"
	"reflect"
	"strconv"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/pion/datachannel"
	"github.com/pion/dtls/v3"
	"github.com/pion/dtls/v3/pkg/crypto/selfsign"
	"github.com/pion/logging"
	"github.com/pion/sctp"
	"github.com/purpshell/meowcaller/relay"
	waBinary "go.mau.fi/whatsmeow/binary"
)

// Not upstream. Two media engines talk through a stand-in relay on this machine, whole path: codec, SRTP, SCTP over
// DTLS over UDP, playout buffer. The line loses and delays datagrams (acknowledgements too), the same seed each time.
// It needs nothing newer than the pinned version's own names, so the same file measures the unpatched library:
// WFX_LOSS_SECONDS=60 WFX_LOSS_TRACE=<folder> go test -v -run VoiceOverALossyLine

type lossyLine struct {
	net.PacketConn
	on          *atomic.Bool
	loss        float64
	late        float64 // share of datagrams that take lateBy longer, so that newer ones overtake them
	in          chan []byte
	mu          sync.Mutex
	rng         *rand.Rand
	other       net.Addr
	up          bool // whether the way to the relay is bad, or the way from it
	down        bool
	there, back chan onItsWay
}

const lateBy = 90 * time.Millisecond

// How long every datagram travels, each way. Without it a packet sent again is there at once, and the old channel looks better than it is.
var travel = 50 * time.Millisecond

type onItsWay struct {
	due     time.Time
	deliver func()
}

// road delivers in order, each when it is due.
func road() chan onItsWay {
	q := make(chan onItsWay, 4096)
	go func() {
		for d := range q {
			time.Sleep(time.Until(d.due))
			d.deliver()
		}
	}()
	return q
}

type anyAddr struct{}

func (anyAddr) Network() string { return "udp" }
func (anyAddr) String() string  { return "client" }

func newLossyLine(seed int64, loss, late float64, up, down bool, on *atomic.Bool) (*lossyLine, error) {
	pc, err := net.ListenPacket("udp4", "127.0.0.1:0")
	if err != nil {
		return nil, err
	}
	l := &lossyLine{PacketConn: pc, on: on, loss: loss, late: late, in: make(chan []byte, 1024), rng: rand.New(rand.NewSource(seed)), up: up, down: down, there: road(), back: road()}
	go func() {
		for {
			buf := make([]byte, 2048)
			n, from, err := pc.ReadFrom(buf)
			if err != nil {
				close(l.in)
				return
			}
			l.mu.Lock()
			l.other = from
			l.mu.Unlock()
			l.carry(l.there, l.up, func() {
				defer func() { _ = recover() }() // a late one after the end
				l.in <- buf[:n]
			})
		}
	}()
	return l, nil
}

func (l *lossyLine) carry(q chan onItsWay, bad bool, deliver func()) {
	if !bad || !l.on.Load() {
		q <- onItsWay{time.Now().Add(travel), deliver}
		return
	}
	l.mu.Lock()
	x, y := l.rng.Float64(), l.rng.Float64()
	l.mu.Unlock()
	switch {
	case x < l.loss:
	case y < l.late:
		time.AfterFunc(travel+lateBy, deliver)
	default:
		q <- onItsWay{time.Now().Add(travel), deliver}
	}
}

func (l *lossyLine) ReadFrom(p []byte) (int, net.Addr, error) {
	b, ok := <-l.in
	if !ok {
		return 0, nil, net.ErrClosed
	}
	return copy(p, b), anyAddr{}, nil
}

func (l *lossyLine) WriteTo(p []byte, _ net.Addr) (int, error) {
	l.mu.Lock()
	to := l.other
	l.mu.Unlock()
	if to == nil {
		return len(p), nil
	}
	b := append([]byte(nil), p...)
	send := func() { _, _ = l.PacketConn.WriteTo(b, to) }
	l.carry(l.back, l.down, send)
	return len(p), nil
}

// relayLeg is the relay's end towards one phone. loose is WhatsApp Web's delivery (unordered, nothing sent again).
func relayLeg(l *lossyLine, loose bool) (*datachannel.DataChannel, error) {
	cert, err := selfsign.GenerateSelfSignedWithDNS("relay")
	if err != nil {
		return nil, err
	}
	conn, err := dtls.ServerWithOptions(l, anyAddr{}, dtls.WithCertificates(cert))
	if err != nil {
		return nil, err
	}
	assoc, err := sctp.ServerWithOptions(sctp.WithNetConn(conn), sctp.WithName("relay"))
	if err != nil {
		return nil, err
	}
	stream, err := assoc.OpenStream(0, sctp.PayloadTypeWebRTCBinary)
	if err != nil {
		return nil, err
	}
	if loose {
		stream.SetReliabilityParams(true, sctp.ReliabilityTypeRexmit, 0)
	}
	return datachannel.Client(stream, &datachannel.Config{Negotiated: true, LoggerFactory: logging.NewDefaultLoggerFactory()})
}

type toneSource struct{ frames atomic.Int64 }

func (s *toneSource) ReadFrame() ([]float32, error) {
	k := s.frames.Add(1) - 1
	f := make([]float32, FrameSamples)
	for i := range f {
		x := float64(int(k)*FrameSamples+i) / SampleRate
		f[i] = float32(0.3 * math.Sin(2*math.Pi*180*x) * (1.2 + math.Sin(2*math.Pi*3*x)) / 2)
	}
	return f, nil
}
func (s *toneSource) Close() error { return nil }

type arrivals struct {
	mu sync.Mutex
	at []time.Time
}

func (a *arrivals) WriteFrame(f []float32) error {
	a.mu.Lock()
	defer a.mu.Unlock()
	for n := len(f); n >= FrameSamples; n -= FrameSamples {
		a.at = append(a.at, time.Now())
	}
	return nil
}
func (a *arrivals) Close() error { return nil }

type lossResult struct {
	sent, played int
	longest      time.Duration // between two frames handed to the speaker side
	bunch        int           // most frames handed over within 40 ms
	stalls       int           // times nothing came for more than 180 ms
	at           []time.Time
	from         time.Time
}

func (r lossResult) String() string {
	return fmt.Sprintf("sent %4d, played %4d, missing %4.1f%%; longest wait %4d ms, waits over 180 ms %3d, biggest bunch %2d frames",
		r.sent, r.played, 100*float64(r.sent-r.played)/float64(max(1, r.sent)), r.longest.Milliseconds(), r.stalls, r.bunch)
}

func voiceOverALossyLine(t *testing.T, loss, late, swapped float64, up, down, looseRelay bool, long time.Duration) lossResult {
	t.Helper()
	var bad atomic.Bool
	lids := [2]string{"111111111111111:1@lid", "222222222222222:2@lid"}
	var lines [2]*lossyLine
	var legs [2]*datachannel.DataChannel
	var calls [2]*Call
	var up2 sync.WaitGroup
	for i := range lines {
		// the speaker's own line is bad on the way up, the listener's on the way down
		l, err := newLossyLine(int64(7+i), loss, late, up && i == 0, down && i == 1, &bad)
		if err != nil {
			t.Fatal(err)
		}
		defer l.Close()
		lines[i] = l
		up2.Add(1)
		go func() {
			defer up2.Done()
			dc, err := relayLeg(l, looseRelay)
			if err != nil {
				t.Error(err)
				return
			}
			legs[i] = dc
		}()
	}
	source, sink := &toneSource{}, &arrivals{}
	for i := range calls {
		c := &Client{}
		c.eng = newEngine(c)
		c.eng.sendCallNode = func(context.Context, waBinary.Node) error { return nil }
		call := &Call{eng: c.eng, id: "CID", peer: peerJID(), phase: CallPhaseCalling}
		calls[i] = call
		c.eng.calls["CID"] = &engineCall{call: call, direction: CallDirectionOutgoing, from: peerJID(), creator: creatorJID(),
			callKey: iota32(), selfLID: lids[i], peerLID: lids[1-i],
			relay: &relayData{relayKeyASCII: []byte("key"), relayTokens: [][]byte{[]byte("token")}, endpoints: []relayEndpoint{{
				relayName: "test", addresses: []relayAddress{{ipv4: "127.0.0.1", port: uint16(lines[i].LocalAddr().(*net.UDPAddr).Port)}}}}}}
		if i == 0 {
			call.Play(source)
		} else {
			call.Receive(sink)
		}
		c.eng.maybeStartMedia("CID")
		defer c.eng.finishCall("CID", "test over")
	}
	up2.Wait()
	if t.Failed() {
		t.FailNow()
	}
	for i := range legs {
		go func() {
			rng := rand.New(rand.NewSource(int64(17 + i)))
			buf := make([]byte, 2048)
			for {
				n, err := legs[i].Read(buf)
				if err != nil {
					return
				}
				if k := relay.ClassifyRelayPacket(buf[:n]); k == relay.RelayPacketRtp || k == relay.RelayPacketRtcp {
					if k == relay.RelayPacketRtp && bad.Load() && rng.Float64() < swapped { // overtaken inside the network
						b := append([]byte(nil), buf[:n]...)
						time.AfterFunc(lateBy, func() { _, _ = legs[1-i].Write(b) })
						continue
					}
					if _, err := legs[1-i].Write(buf[:n]); err != nil && err != io.EOF {
						return
					}
				}
			}
		}()
	}
	time.Sleep(2 * time.Second) // the voice flows before the line turns bad
	count := func() (int, int) {
		sink.mu.Lock()
		defer sink.mu.Unlock()
		return int(source.frames.Load()), len(sink.at)
	}
	s0, p0 := count()
	from := time.Now()
	bad.Store(true)
	time.Sleep(long)
	bad.Store(false)
	time.Sleep(3 * time.Second) // what was held back may still come
	s2, p2 := count()
	r := lossResult{sent: s2 - s0, played: p2 - p0, from: from}
	if f := reflect.ValueOf(calls[1]).MethodByName("AudioStats"); f.IsValid() { // the unpatched library has none
		got := f.Call(nil)[0]
		t.Logf("the listener counted %+v", got)
		if got.FieldByName("Received").Uint() < uint64(r.played) {
			t.Errorf("%d frames were played, but only %+v counted", r.played, got)
		}
	}
	sink.mu.Lock()
	r.at = append(r.at, sink.at[p0:]...)
	sink.mu.Unlock()
	for i := range r.at {
		if i > 0 {
			d := r.at[i].Sub(r.at[i-1])
			r.longest = max(r.longest, d)
			if d > 180*time.Millisecond {
				r.stalls++
			}
		}
		n := 1
		for i+n < len(r.at) && r.at[i+n].Sub(r.at[i]) < 40*time.Millisecond {
			n++
		}
		r.bunch = max(r.bunch, n)
	}
	return r
}

func TestVoiceOverALossyLine(t *testing.T) {
	long := 4 * time.Second
	study := false
	if ms, err := strconv.Atoi(os.Getenv("WFX_LOSS_TRAVEL_MS")); err == nil {
		travel = time.Duration(ms) * time.Millisecond
	}
	if s, err := strconv.Atoi(os.Getenv("WFX_LOSS_SECONDS")); err == nil {
		long, study = time.Duration(s)*time.Second, true
	}
	type way struct {
		name            string
		up, down, loose bool
		swapped         float64
	}
	ways := []way{{"up", true, false, true, 0}}
	losses := []float64{0.05}
	if study {
		ways = []way{{"up", true, false, true, 0}, {"down-strict-relay", false, true, false, 0}, {"down-loose-relay", false, true, true, 0}, {"swapped", false, false, true, 0.05}}
		losses = []float64{0, 0.02, 0.05, 0.10}
	}
	for _, w := range ways {
		for _, loss := range losses {
			if w.swapped > 0 && loss > 0 {
				continue // order alone: 5% of the packets come 90 ms late
			}
			t.Run(fmt.Sprintf("%s/loss%02.0f", w.name, loss*100), func(t *testing.T) {
				t.Parallel()
				late := 0.0
				if loss > 0 {
					late = 0.03
				}
				r := voiceOverALossyLine(t, loss, late, w.swapped, w.up, w.down, w.loose, long)
				t.Logf("%-18s loss %2.0f%% late %.0f%%: %s", w.name, loss*100, late*100, r)
				if dir := os.Getenv("WFX_LOSS_TRACE"); dir != "" {
					out := ""
					for _, at := range r.at {
						out += strconv.FormatInt(at.Sub(r.from).Milliseconds(), 10) + "\n"
					}
					_ = os.WriteFile(filepath.Join(dir, fmt.Sprintf("%s-%02.0f.txt", w.name, loss*100)), []byte(out), 0o644)
				}
				if study {
					return // measuring, old or new: the numbers are the result
				}
				if missing := r.sent - r.played; float64(missing) > float64(r.sent)*(loss+late)*2+3 {
					t.Errorf("more is missing than the line lost: %s", r)
				}
				if r.bunch > 4 {
					t.Errorf("packets were held back and came in a bunch: %s", r)
				}
			})
		}
	}
}
