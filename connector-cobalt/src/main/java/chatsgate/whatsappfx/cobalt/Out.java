package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** The connector's lines to the app. A line is out when the method returns; when nobody reads any more, the program ends. */
final class Out {
    static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static volatile PrintStream real = System.out, log = System.err;
    private static boolean inside;

    private final String number;

    /** For one number: its name begins each of its lines when several share this Java, else null. */
    Out(String number) { this.number = number; }

    private JsonObject line() {
        var line = new JsonObject();
        if (number != null) line.addProperty("number", number); // first, so that the app need not read a line to know whose it is
        return line;
    }

    /** The number is closed: nothing more comes from it. */
    void closed(String error) {
        var line = line();
        line.addProperty("closed", true);
        if (error != null) line.addProperty("error", error);
        write(line);
    }

    /** Whatever a library prints goes to the log, never between the lines. */
    static void takeOver() { System.setOut(System.err); }

    /** In a program of its own no longer: the lines and the log go where that program wants them. */
    static void to(PrintStream lines, PrintStream errors) {
        real = lines;
        log = errors;
        inside = true;
    }

    void event(String name, JsonObject data) {
        var line = line();
        line.addProperty("event", name);
        if (data != null) line.add("data", data);
        write(line);
    }

    void ok(String id, JsonElement result) {
        var line = line();
        line.addProperty("id", id);
        line.addProperty("ok", true);
        line.add("result", result);
        write(line);
    }

    void fail(String id, Throwable error) {
        var line = line();
        line.addProperty("id", id);
        line.addProperty("ok", false);
        line.addProperty("error", error.getMessage() == null ? error.toString() : error.getMessage());
        write(line);
    }

    /** For the log: with several numbers in one Java, the line says whose it is. */
    void note(String text) { log(number == null ? text : "[" + number + "] " + text); }

    static void log(String text) { log.println(text); }

    static JsonObject of(Object... pairs) {
        var object = new JsonObject();
        for (var i = 0; i < pairs.length; i += 2) object.add((String) pairs[i], GSON.toJsonTree(pairs[i + 1]));
        return object;
    }

    private static synchronized void write(JsonObject line) {
        real.writeBytes((GSON.toJson(line) + "\n").getBytes(StandardCharsets.UTF_8));
        real.flush();
        if (real.checkError() && !inside) {
            log("fatal: stdout is closed");
            Runtime.getRuntime().halt(3);
        }
    }
}
