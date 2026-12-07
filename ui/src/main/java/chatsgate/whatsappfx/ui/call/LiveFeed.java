package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.transcribe.CallTranscription;

import java.nio.file.Path;

/** The call window's view of the real {@link CallTranscription}: its one-line state read into the parts the window shows. */
public final class LiveFeed implements TranscriptFeed {

    final CallTranscription t;

    public LiveFeed(CallTranscription t) { this.t = t; }

    @Override public boolean on() { return t.on(); }
    @Override public void toggle() { t.toggle(); }
    @Override public String problem() { return t.problem(); }
    @Override public Path saved() { return t.saved(); }

    @Override
    public LiveEngine engine() {
        var s = state();
        if (s.startsWith("stopped") && !s.contains(" / ")) return LiveEngine.STOPPED;
        if (s.contains("local")) return LiveEngine.LOCAL;
        if (s.startsWith("groq") || s.contains("/ groq")) return LiveEngine.GROQ_ALONE;
        return LiveEngine.CLOUD;
    }

    @Override public boolean enhancing() { return state().contains(" + groq"); }

    @Override
    public String trouble() {
        var s = state();
        var a = s.indexOf(" (");
        var b = s.indexOf(')', Math.max(a, 0));
        return a < 0 || b < 0 ? null : s.substring(a + 2, b);
    }

    String state() {
        var s = t.state();
        return s == null ? "" : s;
    }
}
