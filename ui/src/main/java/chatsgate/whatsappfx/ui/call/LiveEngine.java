package chatsgate.whatsappfx.ui.call;

/** What writes the words of a call now: Deepgram (with Groq's better text after it), Groq alone, the engine on this PC, or nothing left. */
public enum LiveEngine {
    CLOUD, GROQ_ALONE, LOCAL, STOPPED
}
