package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Semaphore;

/** The connector on Cobalt: the arguments, the environment and the lines of the Go connector (main.go). */
public final class Main {
    private static final int AT_ONCE = 4;

    public static void main(String[] args) throws Exception {
        Out.takeOver();
        var options = new HashMap<String, String>();
        for (var i = 0; i < args.length; i++) {
            var name = args[i].replaceFirst("^--?", "");
            var at = name.indexOf('=');
            options.put(at < 0 ? name : name.substring(0, at), at >= 0 ? name.substring(at + 1) : i + 1 < args.length && !args[i + 1].startsWith("-") ? args[++i] : "true");
        }
        var key = System.getenv("WHATSAPPFX_DB_KEY");
        var wishes = new Session.Wishes(options.getOrDefault("device-name", "whatsappfx"), !"false".equals(options.get("full-sync")),
                Integer.parseInt(options.getOrDefault("sync-days", "3650")), Integer.parseInt(options.getOrDefault("quota-mb", "10240")));
        var session = new Session(Session.folder(options.getOrDefault("store", "whatsmeow.db")), Path.of(options.getOrDefault("spool", "spool")), key == null || key.isEmpty() ? null : HexFormat.of().parseHex(key), wishes, live(options.get("calls")));
        Session.started = session;
        Out.event("ready", session.status());
        if (session.loggedIn() && !"false".equals(options.get("connect"))) Thread.startVirtualThread(session::connectUntilUp);
        pump(new Commands(session));
        session.stayOffline();
        System.exit(0);
    }

    private static boolean live(String asked) {
        var calls = asked == null ? System.getenv("WHATSAPPFX_CALLS") : asked;
        return calls != null && calls.strip().equalsIgnoreCase("live");
    }

    private static void pump(Commands commands) throws Exception {
        var places = new Semaphore(AT_ONCE);
        var in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String line; (line = in.readLine()) != null; ) {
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
                Out.ok(id, Out.of("pong", true));
                continue;
            }
            if (cmd.equals("shutdown")) {
                Out.ok(id, Out.of("bye", true));
                return;
            }
            var args = request.has("args") && request.get("args").isJsonObject() ? request.getAsJsonObject("args") : new JsonObject();
            places.acquire();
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
