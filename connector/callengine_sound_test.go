package main

import (
	"math/rand"
	"sort"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/purpshell/meowcaller"
)

// micRun plays minutes of microphone frames against the media loop's own 60 ms clock, in invented time: frames come
// every 60/speed ms, each late by up to jitter, and nothing at all comes during a stall (then all of it at once).
// held false is the microphone path as it was: the first frame goes out at once.
func micRun(held bool, minutes int, speed, jitterMs, stallMs, stallEveryMs float64) (silences, dropped, longest int) {
	b := &audioBridge{muted: new(atomic.Bool), mic: make(chan []float32, micQueue)}
	if !held {
		b.primed = true
		b.pulled.Store(true)
	}
	rng := rand.New(rand.NewSource(5))
	end := float64(minutes) * 60000
	var come []float64
	for at := 5.0; at < end; at += 60 / speed {
		when := at + rng.Float64()*jitterMs
		if stallMs > 0 {
			if into := float64(int(when)%int(stallEveryMs)) - stallEveryMs/2; into >= 0 && into < stallMs {
				when += stallMs - into
			}
		}
		come = append(come, when)
	}
	sort.Float64s(come)
	src, frame, i, run := micSource{b}, make([]float32, 1), 0, 0
	for tick := 60.0; tick < end; tick += 60 {
		for i < len(come) && come[i] <= tick {
			if !offer(b.mic, frame) && b.pulled.Load() {
				b.micDropped.Add(1)
			}
			i++
		}
		if f, _ := src.ReadFrame(); f == nil && b.primed {
			run++
			longest = max(longest, run)
		} else {
			run = 0
		}
	}
	return int(b.silences.Load()), int(b.micDropped.Load()), longest
}

func TestHoldingTwoMicrophoneFramesAgainstTheOldPath(t *testing.T) {
	for _, c := range []struct {
		name                          string
		speed, jitter, stall, everyMs float64
		most                          int // silences allowed in ten minutes
	}{
		{"steady, 20 ms uneven", 1, 20, 0, 0, 0},
		{"uneven by 70 ms", 1, 70, 0, 0, 0},
		{"uneven by 110 ms", 1, 110, 0, 0, 1},
		{"a 100 ms stall every 10 s", 1, 20, 100, 10000, 1},
		{"a 200 ms stall every 10 s", 1, 20, 200, 10000, 2},
		{"clock 0.05% slow", 0.9995, 20, 0, 0, 6},
		{"microphone at 12.9 of 16.67 a second", 12.9 / 16.67, 20, 0, 0, 2400},
	} {
		oldSil, oldDrop, oldLong := micRun(false, 10, c.speed, c.jitter, c.stall, c.everyMs)
		newSil, newDrop, newLong := micRun(true, 10, c.speed, c.jitter, c.stall, c.everyMs)
		t.Logf("%-38s silences in 10 min: old %4d, new %4d; frames dropped: old %d, new %d; longest silence: old %d, new %d frames",
			c.name, oldSil, newSil, oldDrop, newDrop, oldLong, newLong)
		if newSil > c.most || newSil > oldSil {
			t.Errorf("%s: %d silences sent, at most %d expected (the old path: %d)", c.name, newSil, c.most, oldSil)
		}
	}
}

// A placed call's microphone runs while nobody pulls it. What filled up meanwhile must not stay as delay.
func TestAFullMicrophoneQueueIsCutToWhatIsHeld(t *testing.T) {
	b := &audioBridge{muted: new(atomic.Bool), mic: make(chan []float32, micQueue)}
	for i := range 9 {
		offer(b.mic, []float32{float32(i)})
	}
	if f, _ := (micSource{b}).ReadFrame(); f == nil || f[0] != 7 {
		t.Fatalf("the first frame out is %v, want the one before the newest (7)", f)
	}
	if n := b.micDropped.Load(); n != 0 {
		t.Fatalf("frames of the time before the call was picked up were counted as dropped: %d", n)
	}
}

func TestTheSoundLineCarriesEveryCounter(t *testing.T) {
	b := &audioBridge{}
	b.silences.Store(11)
	b.micDropped.Store(12)
	b.outDropped.Store(13)
	got := b.soundLine(meowcaller.AudioStats{Received: 14, Lost: 15, Late: 16, Doubled: 17, Restarts: 18, Pauses: 19})
	for _, want := range []string{"11 silences", "12 microphone", "13 speaker", "14 voice", "15 lost", "16 late", "17 doubled", "18 buffer restarts", "19 pauses"} {
		if !strings.Contains(got, want) {
			t.Errorf("%q is not in %q", want, got)
		}
	}
}

// The build must use the patched meowcaller of this repository: the upstream module has no such counters, and its
// relay channel waits for lost packets. Guards the replace line in go.mod.
func TestTheCallCountsItsPackets(t *testing.T) {
	if got := (&meowcaller.Call{}).AudioStats(); got != (meowcaller.AudioStats{}) {
		t.Fatalf("a new call has counted %+v", got)
	}
	if soundEvery >= 20*time.Second {
		t.Fatal("the daemon logs every 20 s: the counters must come more often")
	}
}

func TestADeadConnectionIsNamedInWords(t *testing.T) {
	if got := endWords("media_lost"); strings.Contains(got, "_") {
		t.Fatalf("the call window would show %q", got)
	}
	if got := endWords("timeout"); got != "timeout" {
		t.Fatalf("another reason was changed to %q", got)
	}
}
