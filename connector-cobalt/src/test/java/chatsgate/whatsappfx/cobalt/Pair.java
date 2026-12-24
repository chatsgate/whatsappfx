package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.nio.file.*;
import java.util.*;

/** Both connectors of one invented person against one stand-in, and what they told the app about their state. */
final class Pair implements AutoCloseable {
    interface Life { void live(Pair pair) throws Exception; }

    private static final Set<String> STATE = Set.of("ready", "pair", "paircode", "connected", "disconnected", "loggedout", "session.reset", "banned", "outdated", "connectfailure");
    final Path folder;
    final StandIn server;
    final Lines go, java;
    final List<Lines> both;

    Pair(Path dir) throws Exception {
        folder = dir;
        server = new StandIn(dir);
        server.person("us", "19990000001", "800000000000001", "Ourselves");
        server.person("anna", "19990000002", "800000000000002", "Anna");
        var env = Map.of("WA_STANDIN", server.address, "WM_LOG", System.getProperty("wm.log", ""));
        go = new Lines("go", List.of(System.getProperty("wfx.go"), "--store", dir.resolve("go.db").toString(), "--spool", dir.resolve("go/spool").toString()), env);
        java = new Lines("java", MainAtStandIn.command(dir, server.certificate, "--store", dir.resolve("java.db").toString(), "--spool", dir.resolve("java/spool").toString()), env);
        both = List.of(go, java);
    }

    /** Runs one after another the parts of a life; one that fails does not stop the others. */
    static void run(Map<String, Life> parts, String... only) throws Exception {
        if (only.length > 0) { // the first part makes the link
            var first = parts.keySet().iterator().next();
            parts.keySet().removeIf(name -> !name.equals(first) && Arrays.stream(only).noneMatch(name::contains));
        }
        try (var pair = new Pair(Files.createTempDirectory("standin"))) {
            for (var part : parts.entrySet()) {
                var start = System.nanoTime();
                try {
                    part.getValue().live(pair);
                } catch (Throwable error) {
                    TryBoth.different++;
                    System.out.println("STOPPED in " + part.getKey() + ": " + error);
                }
                System.out.println(part.getKey() + ": " + (System.nanoTime() - start) / 1_000_000 + " ms");
            }
        }
        System.out.println("same " + TryBoth.same + ", different " + TryBoth.different);
        System.exit(0);
    }

    Map<Lines, Integer> now() { return Map.of(go, go.size(), java, java.size()); }

    void each(Map<Lines, Integer> from, String event) throws Exception { for (var connector : both) connector.event(from.get(connector), event); }

    static JsonObject states(Lines connector, int from) {
        synchronized (connector.all) {
            var list = new JsonArray();
            connector.all.subList(from, connector.all.size()).stream().filter(line -> line.has("event") && STATE.contains(line.get("event").getAsString())).forEach(line -> {
                var copy = line.deepCopy();
                if (copy.has("data") && copy.get("data").isJsonObject()) for (var known : List.of("pushName", "calls")) copy.getAsJsonObject("data").remove(known); // told apart in TryBoth
                // Go tells "disconnected" while the lost connection still counts, and once more for every try that fails
                if (copy.get("event").getAsString().equals("disconnected")) {
                    copy.getAsJsonObject("data").addProperty("connected", false);
                    if (!list.isEmpty() && list.get(list.size() - 1).equals(copy)) return;
                }
                if (copy.get("event").getAsString().equals("banned")) copy.getAsJsonObject("data").addProperty("connected", false);
                if (copy.get("event").getAsString().equals("paircode")) copy.getAsJsonObject("data").addProperty("code", "a code");
                list.add(copy);
            });
            var all = new JsonObject();
            all.add("told", list);
            return all;
        }
    }

    /** Everything both said about their state since then must be the same, in the same order. */
    void compare(String what, Map<Lines, Integer> from) throws Exception {
        TryBoth.compare(what + ", told", states(go, from.get(go)), states(java, from.get(java)));
        var status = new ArrayList<JsonObject>();
        for (var connector : both) {
            var each = connector.ok("status", "{}").getAsJsonObject();
            for (var known : List.of("pushName", "calls")) each.remove(known);
            status.add(each);
        }
        TryBoth.compare(what + ", status", status.get(0), status.get(1));
    }

    String jid(Lines connector) throws Exception { return connector.ok("status", "{}").getAsJsonObject().get("jid").getAsString(); }

    @Override
    public void close() throws Exception { java.close(); go.close(); server.close(); }
}
