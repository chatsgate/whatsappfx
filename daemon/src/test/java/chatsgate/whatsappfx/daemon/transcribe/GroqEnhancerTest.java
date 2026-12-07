package chatsgate.whatsappfx.daemon.transcribe;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** GroqEnhancer against a stand-in server: the request, key rotation on 401 and 429, and every way it keeps the live text. */
class GroqEnhancerTest {

    static short[] pcm(int n) {
        var s = new short[n];
        for (var i = 0; i < n; i++) s[i] = (short) (2000 * Math.sin(i * 0.07));
        return s;
    }

    @Test
    void refusedAndThrottledKeysAreSkippedAndTheRequestIsWhisperVerboseJson() throws Exception {
        try (var g = new FakeGroq()) {
            var en = new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("bad", "busy", "ok")), "whisper-large-v3", "auto");
            var text = en.enhance(pcm(24000), "the blue lantern is on the table");
            assertEquals("The blue lantern is on the table.", text);
            assertNull(en.problem());
            assertEquals(List.of("bad", "busy", "ok"), g.auths);
            var f = g.fields.getLast();
            assertEquals(List.of("whisper-large-v3"), f.get("model"));
            assertEquals(List.of("verbose_json"), f.get("response_format"));
            assertEquals(List.of("word", "segment"), f.get("timestamp_granularities[]"));
            assertFalse(f.containsKey("language"), "auto lets Whisper detect the language");
            var wav = g.files.getLast();
            assertEquals(44 + 48000, wav.length);
            assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
            text = en.enhance(pcm(16000), "the blue lantern is on the table");
            assertNotNull(text);
            assertEquals("ok", g.auths.getLast(), "the refused key is not tried again");
        }
    }

    @Test
    void languageSettingIsSentAsIsoCode() throws Exception {
        try (var g = new FakeGroq()) {
            new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("ok")), "whisper-large-v3", "en-US").enhance(pcm(8000), "hello");
            assertEquals(List.of("en"), g.fields.getLast().get("language"));
        }
    }

    @Test
    void liveTextKeptWhenTheAnswerIsImplausibleOrAnError() throws Exception {
        try (var g = new FakeGroq()) {
            g.reply = n -> "word ".repeat(40).strip();
            assertNull(new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("ok")), "whisper-large-v3", "auto").enhance(pcm(8000), "yes"), "40 words for one is invented");
            var boom = new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("boom")), "whisper-large-v3", "auto");
            assertNull(boom.enhance(pcm(8000), "yes"));
            assertTrue(boom.problem().contains("400"), boom.problem());
            g.retryAfter = "30";
            var busy = new GroqEnhancer(g.uri(), ApiKeys.of("groq", List.of("busy")), "whisper-large-v3", "auto");
            var t0 = System.currentTimeMillis();
            assertNull(busy.enhance(pcm(8000), "yes"));
            assertTrue(System.currentTimeMillis() - t0 < 5000, "a long Retry-After is not waited out");
            assertTrue(busy.problem().contains("throttling"), busy.problem());
        }
        var offline = new GroqEnhancer(URI.create("http://127.0.0.1:9/x"), ApiKeys.of("groq", List.of("ok")), "whisper-large-v3", "auto");
        assertNull(offline.enhance(pcm(8000), "yes"));
        assertTrue(offline.problem().contains("unreachable"), offline.problem());
    }
}
