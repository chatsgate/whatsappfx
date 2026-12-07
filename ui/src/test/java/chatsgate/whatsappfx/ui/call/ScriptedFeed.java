package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.transcribe.TranscriptLine;

import module java.base;

/** A transcription the preview plays by hand: lines pushed to the window's sink, the engine and the saved file set directly. */
final class ScriptedFeed implements TranscriptFeed {

    Consumer<TranscriptLine> sink = l -> {};
    volatile boolean on, enhancing = true;
    volatile LiveEngine engine = LiveEngine.CLOUD;
    volatile String trouble, problem;
    volatile Path saved;

    ScriptedFeed(boolean on) { this.on = on; }

    TranscriptFeed attach(Consumer<TranscriptLine> s) {
        sink = s;
        return this;
    }

    void push(TranscriptLine l) { sink.accept(l.copy()); }

    void push(List<TranscriptLine> lines) { lines.forEach(this::push); }

    @Override public boolean on() { return on; }
    @Override public void toggle() { on = !on; }
    @Override public LiveEngine engine() { return engine; }
    @Override public boolean enhancing() { return enhancing; }
    @Override public String trouble() { return trouble; }
    @Override public String problem() { return problem; }
    @Override public Path saved() { return saved; }
}
