package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

/** The connector on Cobalt: the arguments, the environment and the lines of the Go connector (main.go). With {@code --many} it serves several numbers, see {@link Many}. */
public final class Main {
    private static final int AT_ONCE = 4;

    public static void main(String[] args) throws Exception {
        Out.takeOver();
        var in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        if (List.of(args).equals(List.of("--many"))) new Many().run(in);
        else serve(new Out(null), options(List.of(args)), System.getenv("WHATSAPPFX_DB_KEY"), in::readLine);
        System.exit(0);
    }

    /** All numbers inside the app's own JVM, from where {@code core.InsideJava} calls this; it returns when the app's lines end. */
    public static void inside(InputStream asks, PrintStream says, PrintStream log) throws Exception {
        Out.to(says, log);
        synchronized (System.class) { // Cobalt's log takes the error output that is there when it is made
            var before = System.err;
            System.setErr(log);
            try {
                Class.forName("com.github.auties00.cobalt.telemetry.log.Log");
            } finally {
                System.setErr(before);
            }
        }
        new Many().run(new BufferedReader(new InputStreamReader(asks, StandardCharsets.UTF_8)));
    }

    /** Where the app's lines come from; null at the end. */
    interface Lines {
        String next() throws Exception;

        /** Whether the end is among the lines that wait: then nobody waits for the work before it. */
        default boolean ending() { return false; }
    }

    static Map<String, String> options(List<String> args) {
        var options = new HashMap<String, String>();
        for (var i = 0; i < args.size(); i++) {
            var name = args.get(i).replaceFirst("^--?", "");
            var at = name.indexOf('=');
            options.put(at < 0 ? name : name.substring(0, at), at >= 0 ? name.substring(at + 1) : i + 1 < args.size() && !args.get(i + 1).startsWith("-") ? args.get(++i) : "true");
        }
        return options;
    }

    /** One number, from its opening to the end of its lines or its shutdown; it is saved when this returns. */
    static void serve(Out out, Map<String, String> options, String key, Lines lines) throws Exception {
        var wishes = new Session.Wishes(options.getOrDefault("device-name", "whatsappfx"), !"false".equals(options.get("full-sync")),
                Integer.parseInt(options.getOrDefault("sync-days", "3650")), Integer.parseInt(options.getOrDefault("quota-mb", "10240")));
        var store = Path.of(options.getOrDefault("store", "whatsmeow.db"));
        key = key == null || key.isBlank() ? null : key.strip();
        FirstMove.Failed failed = null;
        try {
            FirstMove.ensure(store, key, out);
        } catch (FirstMove.Failed error) {
            failed = error;
        }
        var session = new Session(out, store, Path.of(options.getOrDefault("spool", "spool")), key == null ? null : HexFormat.of().parseHex(key), wishes, live(options.get("calls")));
        Session.started.add(session);
        out.event("ready", session.status());
        if (failed != null) out.event("movefailed", Out.of("text", failed.getMessage()));
        if (session.loggedIn() && !"false".equals(options.get("connect"))) Thread.startVirtualThread(session::connectUntilUp);
        try {
            pump(out, new Commands(session), lines);
        } finally {
            Session.started.remove(session);
            session.close();
        }
    }

    private static boolean live(String asked) {
        var calls = asked == null ? System.getenv("WHATSAPPFX_CALLS") : asked;
        return calls != null && calls.strip().equalsIgnoreCase("live");
    }

    private static void pump(Out out, Commands commands, Lines lines) throws Exception {
        var places = new Semaphore(AT_ONCE);
        for (String line; (line = lines.next()) != null; ) {
            if (line.isBlank()) continue;
            JsonObject request;
            try {
                request = JsonParser.parseString(line).getAsJsonObject();
            } catch (RuntimeException error) {
                Out.log("bad request line: " + error.getMessage());
                continue;
            }
            var id = request.get("id").getAsString();
            var cmd = request.get("cmd").getAsString();
            if (cmd.equals("ping")) { // the health check: never waits for the others
                out.ok(id, Out.of("pong", true));
                continue;
            }
            if (cmd.equals("shutdown")) {
                out.ok(id, Out.of("bye", true));
                return;
            }
            var args = request.has("args") && request.get("args").isJsonObject() ? request.getAsJsonObject("args") : new JsonObject();
            while (!places.tryAcquire(200, TimeUnit.MILLISECONDS)) if (lines.ending()) return;
            Thread.startVirtualThread(() -> {
                try {
                    commands.handle(id, cmd, args);
                } finally {
                    places.release();
                }
            });
        }
    }
}
