package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.PcmDirection;

import module java.base;

import static chatsgate.whatsappfx.daemon.transcribe.LineState.*;

/**
 * The lines of a call from both voices: each gets an id, a partial while spoken, a final from the live engine, then (when a second
 * pass is set) its audio is cut from the voice's ring with a little padding and the better text replaces the live one (when
 * {@code verbatim}, only if it stays close to it, see {@link Verbatim}). Lines of the
 * two voices whose times cross are both marked overlap. Every change goes to the sink as a snapshot.
 */
final class Utterances {

    static final double PAD_BEFORE = 0.25, PAD_AFTER = 0.35, MIN_OVERLAP = 0.15;
    static final int PARALLEL = 3;

    final Consumer<TranscriptLine> sink;
    final GroqEnhancer enhancer;
    final List<TranscriptLine> finals = new ArrayList<>();
    final Map<Channel, TranscriptLine> partials = new HashMap<>();
    final AtomicInteger seq;
    final Semaphore slots = new Semaphore(PARALLEL);
    int pending;

    Utterances(Consumer<TranscriptLine> sink, GroqEnhancer enhancer, AtomicInteger seq) {
        this.seq = seq;
        this.sink = sink;
        this.enhancer = enhancer;
    }

    synchronized void partial(Channel ch, String text, double start) {
        var l = partials.computeIfAbsent(ch, this::fresh);
        l.text(text).start(start).end(Math.max(start, ch.nowSec())).state(PARTIAL);
        emit(l);
    }

    synchronized void fin(Channel ch, String text, double start, double end, String engine) {
        var l = partials.remove(ch);
        if (l == null) l = fresh(ch);
        l.text(text).original(text).start(start).end(end).state(FINAL).engine(engine);
        finals.add(l);
        for (var o : finals) {
            if (o.channel() == l.channel() || Math.min(o.end(), end) - Math.max(o.start(), start) < MIN_OVERLAP) continue;
            l.overlap(true);
            if (!o.overlap()) emit(o.overlap(true));
        }
        emit(l);
        if (enhancer != null && !enhancer.name().equals(engine)) enhance(ch, l);
    }

    TranscriptLine fresh(Channel ch) {
        return new TranscriptLine().id((ch.direction == PcmDirection.LOCAL ? "L" : "R") + seq.incrementAndGet()).channel(ch.direction).speaker(ch.speaker);
    }

    void enhance(Channel ch, TranscriptLine l) {
        var from = (long) ((l.start() - PAD_BEFORE) * Channel.RATE);
        var to = (long) ((l.end() + PAD_AFTER) * Channel.RATE);
        var live = l.original();
        pending++;
        Thread.ofVirtual().name("stt-enhance").start(() -> {
            try {
                for (var i = 0; i < 30 && ch.clockNow() < to && !ch.closed(); i++) Thread.sleep(50);
                var pcm = ch.cut(from, to);
                if (pcm.length < Channel.RATE / 5) return;
                slots.acquire();
                var started = System.nanoTime();
                try {
                    var better = enhancer.enhance(pcm, live);
                    if (better != null) replace(l, better, (System.nanoTime() - started) / 1_000_000);
                } finally {
                    slots.release();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                Log.warn("call transcription, second pass failed: " + e);
            } finally {
                done();
            }
        });
    }

    synchronized void replace(TranscriptLine l, String better, long ms) {
        if (enhancer.verbatim && !Verbatim.close(l.original(), better)) {
            emit(l.alternative(better).enhancer(enhancer.name()));
            Log.info("call transcription: line " + l.id() + " kept as heard, the second pass differed (" + ms + " ms)");
            return;
        }
        l.text(better).state(ENHANCED).enhancer(enhancer.name());
        emit(l);
        Log.info("call transcription: line " + l.id() + " enhanced in " + ms + " ms");
    }

    synchronized void done() {
        pending--;
        notifyAll();
    }

    /** Waits for the second passes still running, at most {@code max}. */
    synchronized void await(Duration max) {
        var until = System.nanoTime() + max.toNanos();
        try {
            for (long left; pending > 0 && (left = until - System.nanoTime()) > 0; ) wait(Math.max(1, left / 1_000_000));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The finished lines in the order they were started. */
    synchronized List<TranscriptLine> finals() {
        return finals.stream().map(TranscriptLine::copy).sorted(Comparator.comparingDouble(TranscriptLine::start)).toList();
    }

    void emit(TranscriptLine l) {
        try {
            sink.accept(l.copy());
        } catch (RuntimeException e) {
            Log.warn("transcript listener failed: " + e);
        }
    }
}
