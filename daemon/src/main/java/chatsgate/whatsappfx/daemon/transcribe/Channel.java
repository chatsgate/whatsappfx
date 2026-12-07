package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.PcmDirection;

import java.util.ArrayList;
import java.util.List;

/**
 * One voice of a call (the microphone, "Me", or the other side): its audio in a ring that starts at {@link #origin} on the call
 * clock (silence filled in when frames stop coming, so both voices keep the clock and their times compare), the engine stream it
 * feeds, and the way down the engines when one gives up (Deepgram, then Groq alone, then the local engine), sending the next one
 * again what the last had not finished. The stream opens at once, before any sound, so the first words are not late.
 */
final class Channel {

    static final int RATE = 16_000, GAP = RATE / 2, MAX_FILL = RATE * 30, REPLAY = RATE * 15;

    final Transcriber owner;
    final PcmDirection direction;
    final String speaker;
    final PcmRing ring = new PcmRing(180);
    final List<SpeechToText.Stream> streams = new ArrayList<>();
    SpeechToText.Stream stream;
    ChannelListener current;
    String engine;
    int level;
    long origin = -1, finalEndPos;
    boolean closed;
    volatile String fallbackReason;

    Channel(Transcriber owner, PcmDirection direction, String speaker) {
        this.owner = owner;
        this.direction = direction;
        this.speaker = speaker;
        synchronized (this) { open(owner.engines.primary(), 0); }
    }

    /** A frame of the tap, on the media thread; {@code nanoTime} places it on the call clock. */
    synchronized void feed(short[] pcm, long nanoTime) {
        var due = owner.clock.position(nanoTime, pcm.length);
        if (origin < 0) origin = Math.max(0, due);
        var gap = due - origin - ring.position();
        if (gap > GAP) write(new short[(int) Math.min(gap, MAX_FILL)]);
        write(pcm);
    }

    void write(short[] pcm) {
        ring.write(pcm);
        if (stream != null) stream.accept(pcm.clone());
    }

    void open(SpeechToText stt, long from) {
        current = new ChannelListener(this, from, stt.name());
        engine = stt.name();
        stream = stt.open(current);
        streams.add(stream);
    }

    /** The call-clock sample of a ring position. */
    synchronized long clockOf(long ringPos) { return Math.max(0, origin) + ringPos; }

    synchronized long clockNow() { return clockOf(ring.position()); }

    double nowSec() { return clockNow() / (double) RATE; }

    /** Samples between two call-clock positions, as far as the ring still has them. */
    synchronized short[] cut(long from, long to) { return ring.cut(from - Math.max(0, origin), to - Math.max(0, origin)); }

    synchronized boolean closed() { return closed; }

    void partial(ChannelListener l, String text, double start) { owner.lines.partial(this, text, start); }

    void fin(ChannelListener l, String text, double start, double end) {
        synchronized (this) { finalEndPos = Math.max(finalEndPos, (long) (end * RATE) - Math.max(0, origin)); }
        owner.lines.fin(this, text, start, end, l.engine);
    }

    /** The engine gave up on this voice: the next one down takes over from where the last final result ended. */
    void failed(ChannelListener l, String reason) {
        int next;
        synchronized (this) {
            if (l != current || closed) return;
            next = level;
        }
        var fb = owner.engines.fallback(next);
        synchronized (this) {
            if (l != current || closed) return;
            fallbackReason = l.engine + ": " + reason;
            level = next + 1;
            if (fb == null) {
                stream = null;
                current = null;
                engine = null;
                Log.warn("call transcription of " + who() + " stopped: " + reason + "; no other engine to go on with");
                return;
            }
            var from = Math.max(finalEndPos, Math.max(ring.oldest(), ring.position() - REPLAY));
            open(fb, from);
            var back = ring.cut(from, ring.position());
            if (back.length > 0) stream.accept(back);
        }
        Log.warn("call transcription of " + who() + " moved to " + fb.name() + ": " + reason);
    }

    String who() { return direction == PcmDirection.LOCAL ? "the microphone" : "the other side"; }

    /** Ends every stream this voice had and waits for their last words. Not under the lock: an engine's thread may be calling in. */
    void close() {
        List<SpeechToText.Stream> all;
        synchronized (this) {
            closed = true;
            all = List.copyOf(streams);
            stream = null;
        }
        for (var s : all) s.close();
    }
}
