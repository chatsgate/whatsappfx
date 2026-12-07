package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.daemon.call.PcmDirection;
import chatsgate.whatsappfx.daemon.call.PcmTap;

import module java.base;

/**
 * Listens to a call's audio and turns each direction into lines labelled "Me" or with the contact's name. The two voices are
 * handled independently ({@link Channel}), on the call's clock, so both can speak at once; both engine streams open at once, so the
 * first words are not held up by a connection. Frames are copied and handed on; no engine runs on the media thread.
 */
public final class Transcriber implements PcmTap, AutoCloseable {

    final Engines engines;
    final String contact;
    final Utterances lines;
    final CallClock clock;
    final EnumMap<PcmDirection, Channel> channels = new EnumMap<>(PcmDirection.class);
    volatile boolean on = true;

    public Transcriber(Engines engines, String contact, Consumer<TranscriptLine> sink) { this(engines, contact, sink, new CallClock(), new AtomicInteger()); }

    /** {@code clock} and {@code ids} are the call's: a later span of the same call goes on with them. */
    public Transcriber(Engines engines, String contact, Consumer<TranscriptLine> sink, CallClock clock, AtomicInteger ids) {
        this.engines = engines;
        this.contact = contact;
        this.clock = clock;
        this.lines = new Utterances(sink, engines.enhancer(), ids);
        for (var d : PcmDirection.values()) channels.put(d, new Channel(this, d, d == PcmDirection.LOCAL ? "Me" : contact));
    }

    public void enabled(boolean v) { on = v; }

    @Override
    public void frame(String callId, PcmDirection direction, short[] samples, long nanoTime) {
        if (on) channels.get(direction).feed(samples, nanoTime);
    }

    /** Flushes the last words, waits for the engines and for the second passes still running (25 s at most). */
    @Override
    public void close() {
        for (var c : channels.values()) c.close();
        lines.await(Duration.ofSeconds(25));
    }

    /** The finished lines, ordered by start. */
    public List<TranscriptLine> lines() { return lines.finals(); }

    /** What is transcribing now, for the window: the engine of each voice (and why it is not the first), the second pass and its trouble. */
    public String state() {
        var used = new LinkedHashSet<String>();
        var why = new LinkedHashSet<String>();
        for (var c : channels.values()) {
            synchronized (c) { used.add(c.engine == null ? "stopped" : c.engine); }
            if (c.fallbackReason != null) why.add(c.fallbackReason);
        }
        var s = String.join(" / ", used) + (why.isEmpty() ? "" : " (" + String.join("; ", why) + ")");
        var trouble = engines.problem();
        if (trouble != null) s += " (" + trouble + ")";
        var en = engines.enhancer();
        if (en != null && why.isEmpty()) s += en.problem() == null ? " + " + en.name() : " (second pass: " + en.problem() + "; live text kept)";
        return engines.note() == null ? s : s + " · " + engines.note();
    }
}
