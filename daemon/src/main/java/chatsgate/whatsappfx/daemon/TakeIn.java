package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.DaemonClient;
import chatsgate.whatsappfx.wire.Paths2;
import com.google.gson.JsonObject;

import module java.base;

/**
 * Events a number's connector wrote while the app was not there to read them ({@code events-to-take-in.jsonl} in the number's folder,
 * one line each as it came), handled before the connector starts. What says how the connection stands is left out: it is out of date.
 * A file that was taken in is renamed; one taken in twice does no harm, for a message already stored is not stored again.
 */
final class TakeIn {

    static final Set<String> KINDS = Set.of("message", "chat", "contact", "mute", "list", "listchat", "favorites", "chatstate");

    private TakeIn() {}

    static void once(String account, Consumer<JsonObject> handler) {
        var file = Paths2.account(account).resolve("events-to-take-in.jsonl");
        if (!Files.isRegularFile(file)) return;
        var counts = new TreeMap<String, Integer>();
        try (var lines = Files.lines(file)) {
            lines.filter(l -> !l.isBlank()).forEach(l -> {
                try {
                    var e = DaemonClient.GSON.fromJson(l, JsonObject.class);
                    var kind = Json.str(e, "event");
                    if (kind == null || !KINDS.contains(kind)) return;
                    handler.accept(e);
                    counts.merge(kind, 1, Integer::sum);
                } catch (RuntimeException bad) {
                    counts.merge("unreadable", 1, Integer::sum);
                }
            });
        } catch (IOException | UncheckedIOException e) {
            Log.warn("number " + account + ": events kept aside were not all taken in, tried again at the next start: " + e.getMessage());
            return;
        }
        try {
            Files.move(file, file.resolveSibling("events-taken-in-" + System.currentTimeMillis() + ".jsonl"));
        } catch (IOException e) {
            Log.warn("number " + account + ": " + file.getFileName() + " not renamed: " + e.getMessage());
        }
        Log.info("number " + account + ": events kept aside were taken in: " + counts);
    }
}
