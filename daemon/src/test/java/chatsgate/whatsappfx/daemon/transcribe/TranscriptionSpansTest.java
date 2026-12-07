package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.call.PcmDirection.*;
import static chatsgate.whatsappfx.daemon.transcribe.ScriptedStt.at;
import static org.junit.jupiter.api.Assertions.*;

/** Transcription turned off and on again in one call: every span kept, on the call's clock, ids unique, saved once at the end. */
class TranscriptionSpansTest {

    @Test
    void offAndOnAgainKeepsEverySpanSavedOnceAtTheEnd() throws Exception {
        var dir = Files.createTempDirectory("spans");
        var s = new FakeSession("SPANS1");
        var spans = new AtomicInteger();
        Supplier<Engines> engines = () -> {
            var n = spans.incrementAndGet();
            return Engines.just(new ScriptedStt("scripted", at(1.0, l -> l.fin("span " + n + " mine", 0.2, 0.8)), at(1.0, l -> l.fin("span " + n + " theirs", 0.4, 0.9))));
        };
        var events = new CopyOnWriteArrayList<TranscriptLine>();
        var tr = new CallTranscription(new Config(), s, "Asha", events::add, dir, engines);
        var base = System.nanoTime();
        s.frames(LOCAL, 0, 30, base);
        s.frames(REMOTE, 0, 30, base);
        tr.toggle();
        assertFalse(tr.on());
        s.frames(LOCAL, 30, 80, base);
        s.frames(REMOTE, 30, 80, base);
        Thread.sleep(300);
        assertNull(tr.saved(), "nothing is saved before the call ends");
        tr.toggle();
        assertTrue(tr.on());
        s.frames(LOCAL, 80, 120, base);
        s.frames(REMOTE, 80, 120, base);
        s.end();
        for (var i = 0; i < 100 && tr.saved() == null; i++) Thread.sleep(50);
        var md = Files.readString(tr.saved());
        assertTrue(md.contains("00:00.2-00:00.8 · overlap: span 1 mine") && md.contains("00:00.4-00:00.9 · overlap: span 1 theirs"), md);
        assertTrue(md.contains("00:05.0-00:05.6 · overlap: span 2 mine") && md.contains("00:05.2-00:05.7 · overlap: span 2 theirs"), "the second span on the call's clock: " + md);
        assertEquals(4, events.stream().map(TranscriptLine::id).distinct().count(), "ids unique in the call");
        var json = Files.readString(tr.saved().resolveSibling(tr.saved().getFileName().toString().replace(".md", ".json")));
        for (var id : events.stream().map(TranscriptLine::id).distinct().toList()) assertTrue(json.contains("\"id\" : \"" + id + "\""), id + " in " + json);
        try (var files = Files.list(dir)) { assertEquals(2, files.count(), "one transcript (md and json) for the call"); }
    }
}
