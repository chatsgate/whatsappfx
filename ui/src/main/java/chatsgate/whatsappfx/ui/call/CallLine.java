package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.PcmDirection;
import chatsgate.whatsappfx.daemon.transcribe.LineState;
import chatsgate.whatsappfx.daemon.transcribe.TranscriptLine;

import java.util.Set;

/**
 * One line of the window's transcript: the pipeline's latest snapshot of it, and what only the window knows: that it is the echo of
 * the other side heard on this PC's microphone, the person's own correction (the machine's text stays in {@code line}), and the words
 * the better text changed, underlined for a few seconds.
 */
final class CallLine {

    static final double REFINE_MAX_S = 12;

    TranscriptLine line;
    String corrected;
    String echoOf;
    Set<Integer> changed = Set.of();
    long changedUntil, finalAt;

    CallLine(TranscriptLine line) { this.line = line; }

    String id() { return line.id(); }
    boolean me() { return line.channel() == PcmDirection.LOCAL; }
    String speaker() { return me() ? "Me" : line.speaker(); }
    double start() { return line.start(); }
    double end() { return line.end(); }
    boolean partial() { return line.partial(); }
    boolean echo() { return echoOf != null; }
    boolean corrected() { return corrected != null; }
    String machine() { return line.text() == null ? "" : line.text(); }
    String shown() { return corrected != null ? corrected : machine(); }
    double length() { return Math.max(0, end() - start()); }
    int words() { return Words.of(shown()).size(); }

    /** The end so far: a line still spoken lasts until now. */
    double endBy(double now) { return partial() ? Math.max(end(), now) : end(); }

    boolean local() { return line.engine() != null && line.engine().startsWith("local"); }
    boolean enhanced() { return line.state() == LineState.ENHANCED; }
    boolean agreed() { return enhanced() && Words.same(line.text(), line.original()); }

    /** Finished by the live engine and the better text is on its way: the faint shimmer, never longer than {@link #REFINE_MAX_S}. */
    boolean refining(boolean enhancing, long nowMs) {
        return enhancing && line.state() == LineState.FINAL && line.alternative() == null && !local() && !groq() && nowMs - finalAt < REFINE_MAX_S * 1000;
    }

    boolean groq() { return line.engine() != null && line.engine().startsWith("groq"); }
}
