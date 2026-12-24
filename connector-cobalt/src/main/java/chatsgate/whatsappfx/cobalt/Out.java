package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** The connector's lines to the app. A line is out when the method returns; when nobody reads any more, the program ends. */
final class Out {
    static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final PrintStream REAL = System.out;

    private Out() {}

    /** Whatever a library prints goes to the log, never between the lines. */
    static void takeOver() { System.setOut(System.err); }

    static void event(String name, JsonObject data) {
        var line = new JsonObject();
        line.addProperty("event", name);
        if (data != null) line.add("data", data);
        write(line);
    }

    static void ok(String id, JsonElement result) {
        var line = new JsonObject();
        line.addProperty("id", id);
        line.addProperty("ok", true);
        line.add("result", result);
        write(line);
    }

    static void fail(String id, Throwable error) {
        var line = new JsonObject();
        line.addProperty("id", id);
        line.addProperty("ok", false);
        line.addProperty("error", error.getMessage() == null ? error.toString() : error.getMessage());
        write(line);
    }

    static void log(String text) { System.err.println(text); }

    static JsonObject of(Object... pairs) {
        var object = new JsonObject();
        for (var i = 0; i < pairs.length; i += 2) object.add((String) pairs[i], GSON.toJsonTree(pairs[i + 1]));
        return object;
    }

    private static synchronized void write(JsonObject line) {
        REAL.writeBytes((GSON.toJson(line) + "\n").getBytes(StandardCharsets.UTF_8));
        REAL.flush();
        if (REAL.checkError()) {
            log("fatal: stdout is closed");
            Runtime.getRuntime().halt(3);
        }
    }
}
