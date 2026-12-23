package meowcaller

import "testing"

func TestAudioLossCounterTellsLostLateAndDoubledApart(t *testing.T) {
	call := &Call{}
	c := newAudioLossCounter(call)
	for _, seq := range []uint16{65533, 65534, 1, 2} { // 65535 and 0 missing, over the wrap
		c.decoded(1, seq)
	}
	if got := call.AudioStats(); got.Lost != 2 || got.Received != 4 {
		t.Fatalf("after a gap of two: %+v", got)
	}
	c.dropped(1, 0)     // it comes after all
	c.dropped(1, 0)     // and again
	c.dropped(1, 65534) // one that was played already
	c.decoded(1, 3)
	if got, want := call.AudioStats(), (AudioStats{Received: 5, Lost: 1, Late: 1, Doubled: 2}); got != want {
		t.Fatalf("got %+v, want %+v", got, want)
	}
	c.decoded(1, 40000) // a restarted stream is not thousands of lost packets
	if got := call.AudioStats().Lost; got != 1 {
		t.Fatalf("a restart counted as loss: %d", got)
	}
}
