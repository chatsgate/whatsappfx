package chatsgate.whatsappfx.core.ai;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Paths2;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.*;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The request and its answers against a stand-in on this computer; no provider is called and the key is invented. */
class AiCallTest {

    static final String KEY = "invented-key-123";

    FakeProvider fake;

    @BeforeEach void up() throws IOException { fake = new FakeProvider(); }

    @AfterEach void down() { fake.close(); }

    /** The text, or "! " and the reason. */
    String ask(AiTarget t, String key, Duration limit) throws Exception {
        var got = new CompletableFuture<String>();
        AiCall.start(t, () -> key, limit, "the rules", "the chat", (text, problem) -> got.complete(problem == null ? text : "! " + problem));
        return got.get(20, TimeUnit.SECONDS);
    }

    String ask(AiProvider p) throws Exception { return ask(fake.as(p), KEY, AiCall.LIMIT); }

    @Test void theChatCallOfAllButAnthropic() throws Exception {
        for (var p : List.of(AiProvider.GROQ, AiProvider.OPENAI, AiProvider.GEMINI, AiProvider.OTHER)) assertEquals("See you at nine.", ask(p));
        assertEquals(Set.of("/v1/chat/completions"), Set.copyOf(fake.paths));
        assertEquals(List.of("Bearer " + KEY), fake.headers.getFirst().get("Authorization"));
        var o = JsonParser.parseString(fake.bodies.getFirst()).getAsJsonObject();
        assertEquals("test-model", o.get("model").getAsString());
        assertEquals("[{\"role\":\"system\",\"content\":\"the rules\"},{\"role\":\"user\",\"content\":\"the chat\"}]", o.get("messages").toString());
    }

    @Test void anthropicsOwnCall() throws Exception {
        fake.body = "{\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"thinking\",\"thinking\":\"\"},{\"type\":\"text\",\"text\":\"Yes, gladly.\"}]}";
        assertEquals("Yes, gladly.", ask(AiProvider.ANTHROPIC));
        assertEquals("/v1/messages", fake.paths.getFirst());
        assertEquals(List.of(KEY), fake.headers.getFirst().get("X-api-key"));
        assertFalse(fake.headers.getFirst().containsKey("Authorization"));
        var o = JsonParser.parseString(fake.bodies.getFirst()).getAsJsonObject();
        assertEquals("the rules", o.get("system").getAsString());
        assertEquals("[{\"role\":\"user\",\"content\":\"the chat\"}]", o.get("messages").toString());
        fake.body = "{\"stop_reason\":\"refusal\",\"content\":[]}";
        assertTrue(ask(AiProvider.ANTHROPIC).contains("declined"));
    }

    @Test void errorsInPlainWordsWithoutTheKey() throws Exception {
        fake.body = "{\"error\":{\"message\":\"Incorrect API key provided: " + KEY + "\"}}";
        for (var c : Map.of(401, "did not accept the key", 403, "does not allow", 429, "no quota", 402, "no quota", 404, "does not know the model test-model", 400, "did not accept the request", 503, "trouble of its own").entrySet()) {
            fake.status = c.getKey();
            var said = ask(AiProvider.GROQ);
            assertTrue(said.startsWith("! ") && said.contains(c.getValue()), c.getKey() + ": " + said);
            assertFalse(said.contains(KEY));
        }
        fake.status = 400;
        fake.body = "{\"error\":{\"message\":\"API key not valid. Please pass a valid API key.\"}}";
        assertTrue(ask(AiProvider.GEMINI).contains("did not accept the key"));
        fake.status = 200;
        fake.body = "<html>";
        assertTrue(ask(AiProvider.GROQ).contains("does not understand"));
        fake.body = FakeProvider.chat("");
        assertTrue(ask(AiProvider.GROQ).contains("gave no text"));
        // a key no header can carry: Java's own message would quote it
        var bad = ask(fake.as(AiProvider.GROQ), "bad\nkey-456", AiCall.LIMIT);
        assertTrue(bad.startsWith("! ") && !bad.contains("key-456"), bad);
        assertTrue(ask(fake.as(AiProvider.GROQ), null, AiCall.LIMIT).contains("no key"));
        Log.info("end of test");
        var log = Files.readString(Paths2.logFile());
        assertFalse(log.contains(KEY) || log.contains("key-456"));
    }

    @Test void noConnectionAndTooSlow() throws Exception {
        fake.delayMs = 5000;
        assertTrue(ask(fake.as(AiProvider.GROQ), KEY, Duration.ofSeconds(1)).contains("took longer than 1 seconds"));
        var gone = fake.as(AiProvider.GROQ);
        fake.close();
        assertTrue(ask(gone, KEY, AiCall.LIMIT).contains("No connection to Groq"));
    }

    @Test void stoppedTellsNobody() throws Exception {
        fake.delayMs = 700;
        var told = new AtomicInteger();
        var c = AiCall.start(fake.as(AiProvider.GROQ), () -> KEY, AiCall.LIMIT, "s", "u", (t, p) -> told.incrementAndGet());
        for (var i = 0; i < 100 && fake.bodies.isEmpty(); i++) Thread.sleep(20);
        c.stop();
        c.stop();
        Thread.sleep(1200);
        assertEquals(0, told.get());
        assertEquals(1, fake.bodies.size());
    }

    @Test void thinkingInFrontIsDropped() throws Exception {
        fake.body = FakeProvider.chat("<think>They ask\\nabout nine</think>\\n\\nNine is fine.");
        assertEquals("Nine is fine.", ask(AiProvider.OTHER));
    }
}
