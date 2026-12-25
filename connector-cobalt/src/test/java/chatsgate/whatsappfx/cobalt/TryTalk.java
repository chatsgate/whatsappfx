package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Calls between two connectors, each with a person of its own, over the invented WhatsApp and a relay on this PC: Go with Go is the measure,
 * then each with Java, then Java with Java. What the app is told on each side has to be the same as in the measure, and both have to hear the other.
 */
public final class TryTalk {
    private static final List<String> PAIRS = List.of("go-go", "go-java", "java-go", "java-java");
    private static final int SECONDS = Integer.getInteger("talk", 5);

    public static void main(String[] args) throws Exception {
        var results = new ConcurrentHashMap<String, Map<String, JsonObject>>();
        var chosen = args.length == 0 ? PAIRS : List.of(args);
        try (var two = Executors.newFixedThreadPool(2)) { // sound needs its time; four at once would starve each other
            for (var pair : chosen) two.submit(() -> {
                var log = new StringBuffer();
                try {
                    results.put(pair, run(pair, log));
                } catch (Throwable error) {
                    TryBoth.different++;
                    log.append("STOPPED: ").append(error.toString().lines().findFirst().orElse("")).append('\n');
                }
                synchronized (System.out) { System.out.println("== " + pair + "\n" + log); }
            });
        }
        var measure = results.get("go-go");
        if (measure != null) for (var pair : chosen) {
            var result = results.get(pair);
            if (result == null || pair.equals("go-go")) continue;
            for (var each : measure.entrySet()) if (result.containsKey(each.getKey())) compare(pair + ", " + each.getKey(), each.getValue(), result.get(each.getKey()));
        }
        System.out.println("same " + TryBoth.same + ", different " + TryBoth.different);
        System.exit(0);
    }

    /** The rows of the chat and the states of the call, each in their order; which of the two is a moment earlier does not matter to the app. */
    private static void compare(String what, JsonObject go, JsonObject java) {
        for (var kind : List.of("call", "callstate")) {
            List<JsonObject> a = plain(of(go, kind)), b = plain(of(java, kind));
            if (a.size() == b.size()) for (var i = 0; i < a.size(); i++) for (var known : List.of("chatPn", "senderPn")) if (!a.get(i).has(known)) b.get(i).remove(known); // Java knows the number more often
            if (a.equals(b)) {
                TryBoth.same++;
                continue;
            }
            TryBoth.different++;
            System.out.println("DIFFERENT " + what + ", " + kind + "\n  go   " + a.stream().map(TryTalk::brief).toList() + "\n  java " + b.stream().map(TryTalk::brief).toList());
            if (a.size() == b.size()) for (var i = 0; i < a.size(); i++) if (!a.get(i).equals(b.get(i))) {
                var one = a.get(i);
                var other = b.get(i);
                var names = new TreeSet<>(one.keySet());
                names.addAll(other.keySet());
                names.removeIf(name -> Objects.equals(one.get(name), other.get(name)));
                System.out.println("    " + brief(one) + ": " + names.stream().map(name -> name + " " + one.get(name) + " / " + other.get(name)).toList());
            }
        }
    }

    /** Without what says nothing new: the same state twice, and a microphone that is on when nobody said it was off. */
    private static List<JsonObject> plain(List<JsonObject> told) {
        var out = new ArrayList<JsonObject>();
        var muted = false;
        for (var each : told) {
            if (each.has("peerMuted")) {
                var now = each.get("peerMuted").getAsBoolean();
                if (!now && !muted) continue;
                muted = now;
            }
            if (out.isEmpty() || !out.getLast().equals(each)) out.add(each);
        }
        return out;
    }

    private static List<JsonObject> of(JsonObject told, String kind) {
        return told.getAsJsonArray("told").asList().stream().map(JsonElement::getAsJsonObject).filter(each -> each.get("event").getAsString().equals(kind)).map(each -> each.getAsJsonObject("data")).toList();
    }

    private static String brief(JsonObject data) {
        if (data.has("text")) return data.get("text").getAsString();
        var word = data.get("state").getAsString();
        for (var more : List.of("reason", "peerMuted")) if (data.has(more)) word += " " + data.get(more).getAsString();
        return word;
    }

    private static Map<String, JsonObject> run(String pair, StringBuffer log) throws Exception {
        var dir = Files.createTempDirectory("standin");
        var relay = new Relay();
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.tell("{do:relays,body:[{name:'one',caller:" + relay.ports.get(0) + ",callee:" + relay.ports.get(1) + ",rtt:20}]}");
            var kinds = pair.split("-");
            var a = new Phone(connector(kinds[0], dir, "a", server, relay), "us", "19990000001", 300);
            var b = new Phone(connector(kinds[1], dir, "b", server, relay), "anna", "19990000002", 180);
            try {
                server.link("us", a.connector);
                server.link("anna", b.connector);
                return new Conversation(server, a, b, log, kinds[1].equals("java") ? dir.resolve("b") : null).all(SECONDS);
            } finally {
                a.connector.close();
                b.connector.close();
                Files.writeString(Path.of("log-talk-" + pair + ".txt"), "== a\n" + a.connector.log + "== b\n" + b.connector.log + "== server\n" + String.join("\n", server.lines.all.stream().map(Object::toString).toList()) + "\n== relay\n" + relay.log);
            }
        } finally {
            relay.process.destroy();
        }
    }

    static Lines connector(String kind, Path dir, String name, StandIn server, Relay relay) throws Exception {
        var home = Files.createDirectories(dir.resolve(name));
        var env = Map.of("WA_STANDIN", server.address, "WM_LOG", System.getProperty("wm.log", ""), "WA_RELAY", relay.certificate);
        var options = List.of("--calls=live", "--store", home.resolve("a.db").toString(), "--spool", home.resolve("spool").toString());
        var command = new ArrayList<String>();
        if (kind.equals("go")) command.add(System.getProperty("wfx.go"));
        else {
            command.addAll(MainAtStandIn.command(home, server.certificate));
            if (System.getProperty("vm") != null) command.addAll(2, List.of(System.getProperty("vm").split(" "))); // after its own -Xmx
        }
        command.addAll(options);
        return new Lines(kind, command, env);
    }
}
