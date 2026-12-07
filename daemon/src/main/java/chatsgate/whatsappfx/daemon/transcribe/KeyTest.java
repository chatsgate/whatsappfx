package chatsgate.whatsappfx.daemon.transcribe;

import module java.base;
import module java.net.http;

/**
 * Whether the keys of a provider are accepted, by the smallest authenticated request each service has (Deepgram: the key's projects;
 * Groq: its list of models). No audio is sent. The answer counts keys, it never names one.
 */
public final class KeyTest {

    public static final URI DEEPGRAM = URI.create("https://api.deepgram.com/v1/projects"), GROQ = URI.create("https://api.groq.com/openai/v1/models");
    static final int MAX = 10;
    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    private KeyTest() {}

    /** Blocks (up to about ten seconds a key): not on the FX thread. */
    public static String run(String provider, Path folder) {
        return run(provider, ApiKeys.load(provider, folder), "deepgram".equals(provider) ? DEEPGRAM : GROQ);
    }

    static String run(String provider, ApiKeys keys, URI endpoint) {
        var name = "deepgram".equals(provider) ? "Deepgram" : "Groq";
        if (keys.isEmpty()) return name + ": no key to test.";
        int ok = 0, refused = 0, failed = 0;
        String why = null;
        for (var k : keys.keys.stream().limit(MAX).toList()) {
            var auth = "deepgram".equals(provider) ? "Token " + k : "Bearer " + k;
            try {
                var r = HTTP.send(HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10)).header("Authorization", auth).GET().build(),
                        HttpResponse.BodyHandlers.discarding());
                if (r.statusCode() / 100 == 2) ok++;
                else if (r.statusCode() == 401 || r.statusCode() == 403) refused++;
                else { failed++; why = "HTTP " + r.statusCode(); }
            } catch (IOException e) {
                failed++;
                why = e.getClass().getSimpleName().replace("Exception", "").strip() + (e.getMessage() == null ? "" : ": " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return name + ": " + ok + " accepted" + (refused > 0 ? ", " + refused + " refused" : "") + (failed > 0 ? ", " + failed + " not checked (" + why + ")" : "")
                + (keys.size() > MAX ? " (the first " + MAX + " of " + keys.size() + ")" : "") + ".";
    }
}
