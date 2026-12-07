package chatsgate.whatsappfx.daemon.transcribe;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.transcribe.FakeDeepgram.results;
import static org.junit.jupiter.api.Assertions.*;

/** DeepgramStt against a stand-in server: key handling, the request, utterance assembly and times, reconnect, keep-alive, failure. */
class DeepgramSttTest {

    static void feed(SpeechToText.Stream s, double seconds, long pauseMs) throws InterruptedException {
        for (var i = 0; i < seconds * 10; i++) {
            var chunk = new short[1600];
            for (var j = 0; j < chunk.length; j++) chunk[j] = (short) (3000 * Math.sin((i * 1600 + j) * 0.05));
            s.accept(chunk);
            Thread.sleep(pauseMs);
        }
    }

    @Test
    void refusedKeySkippedThenPartialsFinalsAndTheLastWordsOnClose() throws Exception {
        try (var dg = new FakeDeepgram(Set.of("good"))) {
            var once = ConcurrentHashMap.<String>newKeySet();
            dg.script = (conn, n, ctl, ctx) -> {
                if (ctl == null && n >= 16000 && once.add("a")) ctx.send(results(false, false, 0, 1.0, "hello", 0.3, 0.7));
                if (ctl == null && n >= 32000 && once.add("b")) ctx.send(results(true, false, 0, 2.0, "hello", 0.3, 0.7, "there", 0.9, 1.6));
                if (ctl == null && n >= 40000 && once.add("c")) ctx.send(results(true, true, 2.0, 0.5, "general", 2.1, 2.4));
                if (ctl != null && ctl.contains("CloseStream")) {
                    ctx.send(results(true, false, 2.5, 0.5, "bye", 2.6, 2.9));
                    ctx.closeSession();
                }
            };
            var got = new RecordingListener();
            var s = new DeepgramStt(dg.uri(), ApiKeys.of("deepgram", List.of("bad", "good")), "nova-3", "en").open(got);
            feed(s, 3.0, 10);
            assertTrue(got.waitFor(e -> e.contains("fin|hello there general|0.30|2.40"), 5000), got.events.toString());
            s.close();
            assertEquals(List.of("Token bad", "Token good"), dg.auths);
            var q = dg.queries.getFirst();
            for (var p : List.of("model=nova-3", "language=en", "encoding=linear16", "sample_rate=16000", "channels=1", "interim_results=true", "endpointing=500", "utterance_end_ms=1200"))
                assertTrue(q.contains(p), p + " in " + q);
            assertTrue(got.events.contains("partial|hello|0.30"), got.events.toString());
            assertTrue(got.events.contains("partial|hello there|0.30"), got.events.toString());
            assertTrue(got.events.contains("fin|bye|2.60|2.90"), "the words answered to CloseStream: " + got.events);
            assertTrue(dg.controls.stream().anyMatch(c -> c.contains("CloseStream")));
            assertEquals(48000, dg.samples(1));
        }
    }

    @Test
    void aDroppedSocketIsReplacedAndUnfinishedAudioSentAgain() throws Exception {
        try (var dg = new FakeDeepgram(Set.of("good"))) {
            var once = ConcurrentHashMap.<String>newKeySet();
            dg.script = (conn, n, ctl, ctx) -> {
                if (conn == 1 && ctl == null && n >= 24000 && once.add("one")) ctx.send(results(true, true, 0, 1.0, "one", 0.2, 0.6));
                if (conn == 1 && ctl == null && n >= 32000 && once.add("drop")) ctx.closeSession(1011, "test drop");
                if (conn == 2 && ctl == null && n >= 16000 && once.add("two")) ctx.send(results(true, true, 0, 1.0, "two", 0.1, 0.5));
                if (ctl != null && ctl.contains("CloseStream")) ctx.closeSession();
            };
            var got = new RecordingListener();
            var s = new DeepgramStt(dg.uri(), ApiKeys.of("deepgram", List.of("good")), "nova-3", "en").open(got);
            feed(s, 3.0, 25);
            for (var i = 0; i < 250 && dg.connections.get() < 2; i++) Thread.sleep(20);
            assertTrue(got.waitFor(e -> e.contains("fin|two|1.10|1.50"), 5000), "times on the second socket start where the final result ended: " + got.events);
            s.close();
            assertEquals(2, dg.connections.get());
            assertTrue(got.events.contains("fin|one|0.20|0.60"), got.events.toString());
            assertEquals(48000 - 16000, dg.samples(2), "the second socket got the audio from 1.0 s on");
        }
    }

    @Test
    void keepAliveWhileNoAudioFlows() throws Exception {
        try (var dg = new FakeDeepgram(Set.of("good"))) {
            var s = new DeepgramStt(dg.uri(), ApiKeys.of("deepgram", List.of("good")), "nova-3", "auto").open(new RecordingListener());
            feed(s, 0.2, 0);
            for (var i = 0; i < 250 && dg.samples(1) < 3200; i++) Thread.sleep(20);
            for (var i = 0; i < 70 && dg.controls.isEmpty(); i++) Thread.sleep(100);
            assertTrue(dg.controls.stream().anyMatch(c -> c.contains("KeepAlive")), "within 7 s of the last audio: " + dg.controls);
            assertTrue(dg.queries.getFirst().contains("language=multi"), "auto is Deepgram's multilingual mode");
            s.close();
        }
    }

    @Test
    void noKeyAcceptedReportsFailure() throws Exception {
        try (var dg = new FakeDeepgram(Set.of("good"))) {
            var got = new RecordingListener();
            var s = new DeepgramStt(dg.uri(), ApiKeys.of("deepgram", List.of("bad")), "nova-3", "en").open(got);
            feed(s, 0.5, 0);
            assertTrue(got.waitFor(e -> e.stream().anyMatch(x -> x.startsWith("failed|no Deepgram key accepted (401)")), 5000), got.events.toString());
            s.close();
        }
    }

    @Test
    void unreachableReportsFailureAfterRetries() throws Exception {
        int port;
        try (var free = new ServerSocket(0)) { port = free.getLocalPort(); }
        var got = new RecordingListener();
        var s = new DeepgramStt(URI.create("ws://127.0.0.1:" + port + "/v1/listen"), ApiKeys.of("deepgram", List.of("good")), "nova-3", "en").open(got);
        feed(s, 0.3, 0);
        assertTrue(got.waitFor(e -> e.stream().anyMatch(x -> x.startsWith("failed|Deepgram unreachable")), 15000), got.events.toString());
        s.close();
    }
}
