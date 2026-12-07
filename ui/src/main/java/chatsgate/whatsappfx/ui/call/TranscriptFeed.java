package chatsgate.whatsappfx.ui.call;

import java.nio.file.Path;

/**
 * What the call window needs of a call's transcription. The lines themselves come to the sink the window gives when it makes the
 * feed (any thread, the same id again each time a line changes). {@link LiveFeed} is the real one; previews replay a script.
 */
public interface TranscriptFeed {

    /** Transcribing now. */
    boolean on();

    /** F6: off keeps what was heard; on again goes on in the same transcript. */
    void toggle();

    /** What writes the words now; meaningful while {@link #on()}. */
    LiveEngine engine();

    /** A better text follows each finished sentence (Groq). */
    boolean enhancing();

    /** Why the usual engine is not the one in use, or why it stopped; null when all is well. */
    String trouble();

    /** Why transcription cannot start at all (no key, no engine); null when it can. */
    String problem();

    /** The transcript file, once saved after the call; null before. */
    Path saved();
}
