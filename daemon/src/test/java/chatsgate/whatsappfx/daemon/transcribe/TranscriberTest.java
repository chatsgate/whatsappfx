package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.daemon.call.PcmDirection;
import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.call.PcmDirection.*;
import static chatsgate.whatsappfx.daemon.transcribe.ScriptedStt.at;
import static chatsgate.whatsappfx.daemon.transcribe.ScriptedStt.steps;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The two voices together, with stand-in engines and a stand-in second pass: labels, ids, the call clock, overlap, order by start,
 * the enhanced text replacing the live one (both kept in the file), the fallback when the live engine gives up, and silence filled
 * in when frames stop.
 */
class TranscriberTest {

    static final long FRAME_NS = 60_000_000L;

    static final long BASE = System.nanoTime();

    static void frames(Transcriber t, PcmDirection d, int from, int to) {
        for (var i = from; i < to; i++) t.frame("c1", d, new short[960], BASE + (i + 1) * FRAME_NS);
    }

    static void both(Transcriber t, int frames) {
        for (var i = 0; i < frames; i++) {
            t.frame("c1", LOCAL, new short[960], BASE + (i + 1) * FRAME_NS);
            t.frame("c1", REMOTE, new short[960], BASE + (i + 1) * FRAME_NS);
        }
    }

    @Test
    void bothVoicesLabelledOrderedOverlappingAndEnhanced() throws Exception {
        try (var g = new FakeGroq()) {
            g.reply = n -> "Enhanced " + n;
            var local = at(4.2, l -> l.fin("local words", 2.0, 4.0));
            var remote = steps(at(2.0, l -> l.partial("remote", 1.0)), at(3.2, l -> l.fin("remote words", 1.0, 3.0)));
            var en = new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("ok")), "whisper-large-v3", "auto");
            en.verbatim = false;
            var events = new CopyOnWriteArrayList<TranscriptLine>();
            var t = new Transcriber(new Engines(new ScriptedStt("scripted", local, remote), List.of(), en, null), "Asha", events::add);
            both(t, 100);
            t.close();
            var lines = t.lines();
            assertEquals(2, lines.size(), lines.toString());
            var r = lines.get(0);
            var l = lines.get(1);
            assertEquals("Asha", r.speaker());
            assertEquals(REMOTE, r.channel());
            assertEquals("Me", l.speaker());
            assertTrue(r.id().startsWith("R") && l.id().startsWith("L"), r.id() + " " + l.id());
            assertEquals(1.0, r.start(), 1e-9);
            assertEquals(3.0, r.end(), 1e-9);
            assertTrue(r.overlap() && l.overlap(), "1.0-3.0 and 2.0-4.0 cross");
            assertEquals(LineState.ENHANCED, r.state());
            assertEquals("Enhanced " + (53600 - 12000), r.text(), "cut 0.25 s before and 0.35 s after");
            assertEquals("remote words", r.original());
            assertEquals("scripted", r.engine());
            var rStates = events.stream().filter(e -> e.id().equals(r.id())).map(TranscriptLine::state).toList();
            assertEquals(LineState.PARTIAL, rStates.getFirst());
            assertEquals(LineState.ENHANCED, rStates.getLast());
            assertTrue(events.stream().anyMatch(e -> e.id().equals(r.id()) && e.state() == LineState.FINAL && e.overlap()), "the earlier line is sent again with its overlap");
            var dir = Files.createTempDirectory("trfile");
            var text = Files.readString(TranscriptFile.write(dir, "Asha", "c1", "test", lines));
            assertTrue(text.contains("**Asha** 00:01.0-00:03.0 · enhanced · overlap: Enhanced 41600"), text);
            assertTrue(text.contains("> live (scripted): remote words"), text);
            assertTrue(text.indexOf("**Asha**") < text.indexOf("**Me**"), "ordered by start");
        }
    }

    @Test
    void aSecondPassThatRewritesIsNotedAndNotUsed() throws Exception {
        try (var g = new FakeGroq()) {
            g.reply = n -> "He went to the market.";
            var remote = at(3.2, l -> l.fin("he go market", 1.0, 3.0));
            var en = new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("ok")), "whisper-large-v3", "auto");
            var t = new Transcriber(new Engines(new ScriptedStt("scripted", at(9, l -> {}), remote), List.of(), en, null), "Asha", e -> {});
            both(t, 100);
            t.close();
            var r = t.lines().getFirst();
            assertEquals(LineState.FINAL, r.state());
            assertEquals("he go market", r.text());
            assertEquals("He went to the market.", r.alternative());
            var dir = Files.createTempDirectory("trfile");
            var md = TranscriptFile.write(dir, "Asha", "c1", "test", t.lines());
            var text = Files.readString(md);
            assertTrue(text.contains("· second pass differed: he go market"), text);
            assertTrue(text.contains("> not used (groq whisper-large-v3): He went to the market."), text);
            var json = Files.readString(md.resolveSibling(md.getFileName().toString().replace(".md", ".json")));
            assertTrue(json.contains("\"alternative\""), json);
        }
    }

    @Test
    void liveEngineGivesUpAndTheLocalOneTakesOverWithTheUnfinishedAudio() throws Exception {
        var primary = new ScriptedStt("deepgram nova-3", at(1.0, l -> l.failed("test outage")));
        var local = new ScriptedStt("local", at(1.0, l -> l.fin("after fallback", 0.5, 0.9)));
        var events = new CopyOnWriteArrayList<TranscriptLine>();
        var t = new Transcriber(new Engines(primary, List.of(() -> local), null, null), "Asha", events::add);
        frames(t, LOCAL, 0, 40);
        t.close();
        assertTrue(t.state().startsWith("local / deepgram nova-3 (deepgram nova-3: test outage)"), t.state());
        assertEquals(1, local.opened.get());
        assertTrue(local.received.getFirst().get() >= 16000, "the fallback got the audio heard so far again");
        var line = t.lines().getFirst();
        assertEquals("local", line.engine());
        assertEquals("Me", line.speaker());
        assertEquals(0.5, line.start(), 1e-9);
    }

    @Test
    void downTheLadderDeepgramThenGroqAloneThenLocal() {
        var primary = new ScriptedStt("deepgram nova-3", at(1.0, l -> l.failed("offline")));
        var groq = new ScriptedStt("groq whisper-large-v3", at(1.0, l -> l.failed("Groq unreachable")));
        var local = new ScriptedStt("local engine (experimental)", at(1.0, l -> l.fin("from the last resort", 0.2, 0.8)));
        var t = new Transcriber(new Engines(primary, List.of(() -> groq, () -> local), null, null), "Asha", x -> {});
        frames(t, LOCAL, 0, 30);
        t.close();
        assertEquals(1, groq.opened.get(), "Groq alone came first");
        assertEquals(1, local.opened.get(), "the local engine only after Groq failed too");
        assertTrue(t.state().contains("local engine (experimental)") && t.state().contains("Groq unreachable"), t.state());
        assertEquals("local engine (experimental)", t.lines().getFirst().engine());
    }

    @Test
    void groqAloneLinesAreNotSentToGroqAgain() throws Exception {
        try (var g = new FakeGroq()) {
            var en = new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("ok")), "whisper-large-v3", "auto");
            var t = new Transcriber(new Engines(new ScriptedStt(en.name(), at(1.0, l -> l.fin("said once", 0.2, 0.8))), List.of(), en, null), "Asha", x -> {});
            frames(t, LOCAL, 0, 30);
            t.close();
            assertEquals(LineState.FINAL, t.lines().getFirst().state());
            assertTrue(g.auths.isEmpty(), "no second pass on Whisper's own text");
        }
    }

    @Test
    void silenceFilledInWhenTheOtherSideSendsNoFrames() {
        var t = new Transcriber(Engines.just(new ScriptedStt("s")), "Asha", x -> {});
        frames(t, REMOTE, 0, 10);
        frames(t, REMOTE, 50, 51);
        assertEquals(51 * 960, t.channels.get(REMOTE).ring.position(), "2.4 s without frames became silence on the clock");
        t.close();
    }
}
