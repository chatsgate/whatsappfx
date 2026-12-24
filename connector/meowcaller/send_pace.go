package meowcaller

import (
	"context"
	"time"
)

// Ours, not upstream (PATCHES.md): the beat of the send loop. A time.Ticker skips the beats that pass while the loop is
// busy or the machine is, and every beat skipped is a frame of speech that is never sent: on a busy PC one in twenty.
// Here a beat that was missed is made up for at once.
type sendPace struct {
	every time.Duration
	next  time.Time
}

// Further behind than this (the PC slept, or stood still) the beat starts anew: nobody holds that much sound to send.
const sendPaceBehind = 4

func newSendPace(every time.Duration) *sendPace {
	return &sendPace{every: every, next: time.Now()}
}

// due moves on to the next beat and says how long it is until then; 0 or less: send now.
func (p *sendPace) due(now time.Time) time.Duration {
	p.next = p.next.Add(p.every)
	if now.Sub(p.next) > sendPaceBehind*p.every {
		p.next = now
	}
	return p.next.Sub(now)
}

// wait returns at the next beat; false: the call is over.
func (p *sendPace) wait(ctx context.Context) bool {
	d := p.due(time.Now())
	if d <= 0 {
		return ctx.Err() == nil
	}
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-t.C:
		return true
	}
}
