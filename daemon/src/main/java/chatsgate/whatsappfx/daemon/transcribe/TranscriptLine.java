package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.daemon.call.PcmDirection;
import datapotter.datahelper.Data;

/**
 * One utterance of a call transcript, as the window and the saved file see it. The same {@code id} comes again each time it
 * changes: partial while spoken, final from the live engine, enhanced when the second pass replaced the text ({@code original}
 * keeps the live engine's); a second pass that strayed is only noted in {@code alternative}. {@code start} and {@code end} are seconds on the call clock, shared by both sides, so lines of the
 * two speakers can be ordered and {@code overlap} says another speaker talked at the same time.
 */
@Data
public final class TranscriptLine extends TranscriptLine_A {

    String id;
    PcmDirection channel;
    String speaker;
    String text;
    String original;
    LineState state;
    String engine;
    String enhancer;
    /** The second pass's text when it strayed from the live one and was not used. */
    String alternative;
    double start;
    double end;
    boolean overlap;

    public boolean partial() { return state == LineState.PARTIAL; }

    /** A snapshot that later changes to this line do not touch: what listeners get. */
    public TranscriptLine copy() { return toRecord().toMutable(); }
}
