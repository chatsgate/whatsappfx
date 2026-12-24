package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.wire.linked.device.pairing.ClientAppVersion;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.regex.Pattern;

/** The number WhatsApp's own web page carries; read only after the server refused ours (outdated.go). */
final class Version {
    private static final Pattern NUMBER = Pattern.compile("\"client_revision\":(\\d+),");
    private static final Duration LIMIT = Duration.ofSeconds(20);

    private Version() {}

    static ClientAppVersion newest() throws Exception {
        try (var client = HttpClient.newBuilder().connectTimeout(LIMIT).build()) {
            var request = HttpRequest.newBuilder(URI.create("https://web.whatsapp.com/")).timeout(LIMIT)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36")
                    .header("Sec-Fetch-Dest", "document").header("Sec-Fetch-Mode", "navigate").header("Sec-Fetch-Site", "none").header("Sec-Fetch-User", "?1")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8").header("Accept-Language", "en-US,en;q=0.9").build();
            var answer = client.send(request, HttpResponse.BodyHandlers.ofString());
            var found = NUMBER.matcher(answer.body());
            if (answer.statusCode() != 200 || !found.find()) throw new IllegalStateException("no version number on the page (status " + answer.statusCode() + ")");
            return new ClientAppVersion(2, 3000, Integer.parseInt(found.group(1)));
        }
    }
}
