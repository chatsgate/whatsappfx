package meowcaller

import "sync/atomic"

// Not upstream: counters for whatsappfx's sound-check log line.

// AudioStats is what became of the other side's voice packets of a call so far.
type AudioStats struct {
	Received uint64 // decoded
	Lost     uint64 // never came, as far as the sequence numbers tell
	Late     uint64 // came after a newer one: dropped, too late to play
	Doubled  uint64 // came twice: the second dropped
	Restarts uint64 // a timestamp went backwards: the playout buffer threw away what it held and waited again
	Pauses   uint64 // nothing came for over 2 s of the stream: the buffer waits again, which is as it should be
}

// AudioStats returns the call's counters; safe at any time, also after the call.
func (c *Call) AudioStats() AudioStats {
	return AudioStats{
		Received: c.audioCounts.received.Load(),
		Lost:     c.audioCounts.lost.Load(),
		Late:     c.audioCounts.late.Load(),
		Doubled:  c.audioCounts.doubled.Load(),
		Restarts: c.audioCounts.restarts.Load(),
		Pauses:   c.audioCounts.pauses.Load(),
	}
}

type audioCounts struct {
	received, lost, late, doubled, restarts, pauses atomic.Uint64
}

// audioLossCounter tells lost, late and doubled packets apart. A gap counts as lost at once; a packet of that gap
// that still comes is late instead. One per media loop, used by it alone.
type audioLossCounter struct {
	to      *audioCounts
	streams map[uint32]*audioSeen
}

type audioSeen struct {
	highest uint16
	seen    uint64 // bit i: highest-i arrived
}

func newAudioLossCounter(call *Call) *audioLossCounter {
	to := &audioCounts{}
	if call != nil {
		to = &call.audioCounts
	}
	return &audioLossCounter{to: to, streams: map[uint32]*audioSeen{}}
}

// decoded notes a packet that was decoded: the newest of its stream, or the first of a restarted one.
func (c *audioLossCounter) decoded(ssrc uint32, seq uint16) {
	c.to.received.Add(1)
	s := c.streams[ssrc]
	if s == nil {
		c.streams[ssrc] = &audioSeen{highest: seq, seen: 1}
		return
	}
	step := int16(seq - s.highest)
	if step <= 0 || step > lateAudioWindow {
		s.highest, s.seen = seq, 1
		return
	}
	c.to.lost.Add(uint64(step - 1))
	s.seen = s.seen<<uint(step) | 1
	s.highest = seq
}

// dropped notes a packet the late filter turned away.
func (c *audioLossCounter) dropped(ssrc uint32, seq uint16) {
	s := c.streams[ssrc]
	if s == nil {
		return
	}
	behind := s.highest - seq
	if behind < 64 && s.seen>>behind&1 == 1 {
		c.to.doubled.Add(1)
		return
	}
	c.to.late.Add(1)
	if behind < 64 {
		s.seen |= 1 << behind
		c.to.lost.Add(^uint64(0)) // it was counted as lost when the newer one came
	}
}
