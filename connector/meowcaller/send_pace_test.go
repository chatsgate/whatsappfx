package meowcaller

import (
	"context"
	"testing"
	"time"
)

func TestSendPaceMakesUpForMissedBeats(t *testing.T) {
	const every = 60 * time.Millisecond
	start := time.Unix(1000, 0)
	p := &sendPace{every: every, next: start}
	now, sent := start, 0
	for now.Sub(start) < 60*time.Second {
		if d := p.due(now); d > 0 {
			now = now.Add(d)
		}
		sent++
		now = now.Add(5 * time.Millisecond) // the encoder
		if sent%40 == 0 {
			now = now.Add(150 * time.Millisecond) // the PC is busy elsewhere
		}
	}
	if sent < 998 || sent > 1002 {
		t.Fatalf("%d frames sent in a minute, want 1000", sent)
	}
}

func TestSendPaceStartsAnewAfterALongStop(t *testing.T) {
	const every = 60 * time.Millisecond
	start := time.Unix(1000, 0)
	p := &sendPace{every: every, next: start}
	now := start.Add(10 * time.Second)
	atOnce := 0
	for p.due(now) <= 0 {
		if atOnce++; atOnce > sendPaceBehind+1 {
			t.Fatal("it sends everything it missed while it stood still")
		}
	}
}

func TestSendPaceKeepsTimeAndEnds(t *testing.T) {
	ctx, cancel := context.WithCancel(context.Background())
	p := newSendPace(20 * time.Millisecond)
	start := time.Now()
	for range 25 {
		if !p.wait(ctx) {
			t.Fatal("ended by itself")
		}
		if time.Since(start)%3 == 0 {
			time.Sleep(30 * time.Millisecond)
		}
	}
	if d := time.Since(start); d < 490*time.Millisecond || d > 700*time.Millisecond {
		t.Errorf("25 beats of 20 ms took %v", d)
	}
	cancel()
	if p.wait(ctx) {
		p.next = time.Now()
		if p.wait(ctx) {
			t.Error("goes on after the call ended")
		}
	}
}
