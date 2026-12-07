package chatsgate.whatsappfx.daemon.transcribe;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The keys as Settings shows them, from made-up key files in a scratch folder (never the real speechfx keys folder). */
class KeyFilesTest {

    static final String FILE = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<groq_keys>\n"
            + "    <groq_key account=\"a@example.org\" enabled=\"y\">gsk_fake_on</groq_key>\n"
            + "\t<groq_key account=\"b@example.org\">gsk_fake_bare</groq_key>\n"
            + "\t<groq_key account=\"c@example.org\" enabled=\"Y\">gsk_fake_upper</groq_key>\n"
            + "\t<groq_key account=\"d@example.org\" enabled=\"n\">gsk_fake_n</groq_key>\n"
            + "\t<groq_key account=\"e@example.org\" enabled=\"no\">gsk_fake_no</groq_key>\n"
            + "\t<groq_key account=\"f@example.org\" enabled=\"false\">gsk_fake_false</groq_key>\n</groq_keys>\n";

    @Test
    void aKeyIsOnOnlyWhenItsFlagIsMissingEmptyOrYAsSpeechfxReadsIt() throws Exception {
        var dir = Files.createTempDirectory("keys");
        Files.writeString(dir.resolve("groq_keys.xml"), FILE);
        assertEquals(List.of("gsk_fake_on", "gsk_fake_bare", "gsk_fake_upper"), ApiKeys.load("groq", dir).keys);
        var status = KeyFiles.status("groq", dir);
        assertEquals(dir.resolve("groq_keys.xml") + ": 3 usable keys, 3 switched off", status);
        assertFalse(status.contains("gsk_"), "the status never shows a key");
    }

    @Test
    void noFileNoKey() throws Exception {
        var dir = Files.createTempDirectory("keys").resolve("missing");
        assertTrue(KeyFiles.status("deepgram", dir).startsWith("no key ("));
        assertTrue(ApiKeys.load("deepgram", dir).isEmpty());
        assertEquals("Deepgram: no key to test.", KeyTest.run("deepgram", dir));
        assertFalse(Files.exists(dir), "reading makes nothing");
    }

    @Test
    void theTestCountsAcceptedAndRefusedKeysWithoutNamingThem() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/projects", x -> {
            var ok = "Token good".equals(x.getRequestHeaders().getFirst("Authorization"));
            x.sendResponseHeaders(ok ? 200 : 401, -1);
            x.close();
        });
        server.start();
        try {
            var said = KeyTest.run("deepgram", ApiKeys.of("deepgram", List.of("good", "bad")), URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/projects"));
            assertEquals("Deepgram: 1 accepted, 1 refused.", said);
        } finally {
            server.stop(0);
        }
    }
}
