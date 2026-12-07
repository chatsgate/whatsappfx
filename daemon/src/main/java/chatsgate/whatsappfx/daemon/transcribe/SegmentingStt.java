package chatsgate.whatsappfx.daemon.transcribe;

import java.util.concurrent.CompletableFuture;

/**
 * Streaming on top of a whole-utterance {@link Decoder}: an energy gate finds where each utterance starts and ends, a partial is
 * decoded from the growing utterance about every 1.2 s of speech (when asked for), and the final when a pause of 0.7 s closes it.
 * Time is counted in samples, not the clock, so a file fed faster than real time gives the same text. A decoder that fails twice
 * in a row ends the stream with {@link Listener#failed}.
 */
public final class SegmentingStt implements SpeechToText {

    static final int RATE = 16_000;

    final CompletableFuture<Decoder> decoder;
    final Runnable onClose;
    final String name;
    final boolean partials;

    /** The decoder may still be loading; decoding waits for it. */
    public SegmentingStt(CompletableFuture<Decoder> decoder) { this(decoder, () -> {}, "local", true); }

    public SegmentingStt(CompletableFuture<Decoder> decoder, Runnable onClose, String name, boolean partials) {
        this.decoder = decoder;
        this.onClose = onClose;
        this.name = name;
        this.partials = partials;
    }

    @Override public Stream open(Listener l) { return new SegmentStream(this, l); }

    @Override public String name() { return name; }

    @Override
    public String problem() {
        if (!decoder.isCompletedExceptionally()) return null;
        var e = decoder.exceptionNow();
        return name + ": " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
    }

    @Override public void close() { onClose.run(); }

    static double rms(short[] s) {
        double sum = 0;
        for (var v : s) sum += (double) v * v;
        return Math.sqrt(sum / Math.max(1, s.length));
    }
}
