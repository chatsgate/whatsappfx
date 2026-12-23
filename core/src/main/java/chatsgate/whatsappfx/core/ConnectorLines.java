package chatsgate.whatsappfx.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import chatsgate.whatsappfx.wire.DaemonClient;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.BiConsumer;

/**
 * Reading what the connector writes (PRP 002A). The two readers only read and route: an answer completes its call here, an event is
 * handed to {@link ConnectorEvents}. They leave their loop only when the stream ends, never on an error, because a reader that ends
 * closes its end of the pipe under a connector that is still writing.
 */
final class ConnectorLines {

    private final BiConsumer<JsonObject, String> reply;
    private final ConnectorEvents events;
    private volatile long lastLineAt;
    private int odd, errors;

    ConnectorLines(BiConsumer<JsonObject, String> reply, ConnectorEvents events) {
        this.reply = reply;
        this.events = events;
    }

    void readOut(Process p) {
        try (var r = p.inputReader(StandardCharsets.UTF_8)) {
            for (String line; (line = next(r, "output")) != null; ) {
                lastLineAt = System.currentTimeMillis();
                try {
                    route(line);
                } catch (Throwable t) {
                    trouble("a line of its output", t);
                }
            }
        } catch (IOException e) {
            Log.warn("connector stdout closed: " + e.getMessage());
        }
    }

    void readErr(Process p) {
        try (var r = p.errorReader(StandardCharsets.UTF_8)) {
            for (String line; (line = next(r, "log")) != null; ) {
                try {
                    Log.info("[connector] " + line);
                } catch (Throwable ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    /** The next line; null when the stream ended or was closed. An error that is not about the stream (out of memory on a huge line) loses that line only. */
    private String next(BufferedReader r, String what) {
        while (true) {
            try {
                return r.readLine();
            } catch (IOException e) {
                return null;
            } catch (Throwable t) {
                trouble("reading its " + what, t);
                pause();
            }
        }
    }

    void route(String line) throws InterruptedException {
        if (line.isBlank()) return;
        var e = parse(line);
        if (!(e instanceof JsonObject o)) {
            ignored(line);
            return;
        }
        if (o.has("event")) {
            events.put(o, line.length());
            return;
        }
        var id = o.get("id");
        if (id == null || !id.isJsonPrimitive()) {
            ignored(line);
            return;
        }
        reply.accept(o, id.getAsString());
    }

    private static JsonElement parse(String line) {
        try {
            return DaemonClient.GSON.fromJson(line, JsonElement.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A line that is neither an answer nor an event: its size and its start go to the log (the first five, then one in a hundred), so the next report says what it was. */
    private void ignored(String line) {
        if (odd++ >= 5 && odd % 100 != 0) return;
        var head = line.length() > 40 ? line.substring(0, 40) + "…" : line;
        Log.warn("connector line ignored (" + line.length() + " chars, not an answer or an event): " + head.replaceAll("\\p{Cntrl}", "?"));
    }

    private void trouble(String where, Throwable t) {
        if (errors++ >= 20 && errors % 100 != 0) return;
        try {
            Log.error("connector reader: " + where + " failed; reading on", t);
        } catch (Throwable ignored) {
        }
    }

    private static void pause() {
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    long quietSeconds() {
        var at = lastLineAt;
        return at == 0 ? -1 : (System.currentTimeMillis() - at) / 1000;
    }
}
