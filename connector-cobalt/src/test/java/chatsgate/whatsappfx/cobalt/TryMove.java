package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.nio.file.*;
import java.util.*;

/**
 * One linked device goes from the Go connector to the one on Cobalt, back, there again and back, without linking again: the first
 * step planned with a real number. People write all the time, also while neither connector runs.
 */
public final class TryMove {
    private static final String KEY = "5a".repeat(32), ANNA = "19990000002@s.whatsapp.net", GROUP = "120363000000000001";
    private static int good, bad;
    private static final List<String> all = new ArrayList<>(); // what each run told the app, over all runs
    private static final Set<String> written = new LinkedHashSet<>();
    private static StandIn server;
    private static Path dir;
    private static Map<String, String> env;
    private static String jid = "", saved = "";

    public static void main(String[] args) throws Exception {
        dir = Files.createTempDirectory("standin");
        try (var made = new StandIn(dir)) {
            server = made;
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.person("ben", "19990000003", "800000000000003", "Ben");
            for (var i = 1; i <= 8; i++) server.person("new" + i, "1999000001" + i, "80000000000001" + i, "New " + i);
            server.tell("{do:prop,id:'9435',name:'1'}"); // private chats go by the hidden id
            server.tell("{do:group,id:'" + GROUP + "',name:'Test group',members:[anna,ben,us]}");
            env = Map.of("WA_STANDIN", server.address, "WHATSAPPFX_DB_KEY", KEY, "WM_LOG", System.getProperty("wm.log", ""));
            try {
                run(1, false, 1);
                move(true);
                run(2, true, 2); // stopped and started again in between
                move(false);
                run(4, false, 2);
                move(true);
                run(6, true, 1);
                move(false);
                run(7, false, 1);
            } catch (Throwable error) {
                bad++;
                System.out.println("STOPPED: " + error + "\n" + server.lines.tail());
            }
            for (var id : written) check(id + " was told once", all.stream().filter(id::equals).count() == 1, all.stream().filter(id::equals).count());
            synchronized (server.lines.all) {
                server.lines.all.stream().map(Object::toString).filter(line -> line.contains("\"error\"") || line.contains("retry") || line.contains("\"removed\"")).distinct().limit(20)
                        .forEach(line -> check("the server saw no fault", false, Lines.cut(line)));
            }
        }
        System.out.println("good " + good + ", bad " + bad);
        System.exit(0);
    }

    private static void check(String what, boolean fits, Object seen) {
        if (fits) good++;
        else if (++bad <= 30) System.out.println("BAD " + what + ": " + seen);
    }

    private static Lines start(boolean java) throws Exception {
        var store = List.of("--store", dir.resolve("session/whatsmeow.db").toString(), "--spool", dir.resolve("spool").toString());
        Files.createDirectories(dir.resolve("session"));
        if (java) return new Lines("java", MainAtStandIn.command(dir, server.certificate, store.toArray(String[]::new)), env);
        var command = new ArrayList<>(List.of(System.getProperty("wfx.go")));
        command.addAll(store);
        return new Lines("go", command, env);
    }

    private static void move(boolean toCobalt) throws Exception {
        write("moving to " + (toCobalt ? "cobalt" : "go"));
        var start = System.nanoTime();
        var command = List.of("java", "-Xmx300m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "--add-modules", "jdk.incubator.vector", "--enable-native-access=ALL-UNNAMED", "-Duser.home=" + dir,
                "-cp", System.getProperty("java.class.path"), Move.class.getName(), toCobalt ? "to-cobalt" : "to-go", System.getProperty("wfx.bridge"), dir.resolve("session/whatsmeow.db").toString());
        for (var twice = 0; twice < (toCobalt ? 2 : 1); twice++) { // the same command once more must do no harm
            var builder = new ProcessBuilder(command).redirectErrorStream(true);
            builder.environment().put("WHATSAPPFX_DB_KEY", KEY);
            var process = builder.start();
            var text = new String(process.getInputStream().readAllBytes());
            check("the move", process.waitFor() == 0, text);
            if (process.exitValue() != 0) throw new IllegalStateException("not moved");
        }
        System.out.println((toCobalt ? "to Cobalt" : "to Go") + ": " + (System.nanoTime() - start) / 1_000_000 + " ms");
        // the one in Go must not log in with what it gave away; the one on Cobalt takes over what it finds (TryFirstMove), so it is not asked
        if (toCobalt) try (var wrong = start(false)) {
            Thread.sleep(1500);
            synchronized (wrong.all) {
                check("the old owner stays out", wrong.all.stream().noneMatch(line -> line.toString().contains("\"connected\":true")), wrong.all);
            }
        }
    }

    private static int letters, strangers;

    private static void write(String when) throws Exception {
        for (var each : List.of("anna us", "anna " + GROUP, "ben " + GROUP, "anna us", "new" + (++strangers % 8 + 1) + " us")) {
            var id = "M" + ++letters;
            written.add(id);
            var words = each.split(" ");
            server.say(words[0], words[1], id, "text", "{conversation:'" + id + " " + when + "'}");
        }
    }

    /** One owner's time: starts it, reads what waited, talks, changes a name, stops; as often as said. */
    private static void run(int number, boolean java, int times) throws Exception {
        for (var time = 0; time < times; time++) {
            var name = (java ? "java " : "go ") + (number + time);
            if (time > 0) write("while off");
            var from = letters;
            try (var connector = start(java)) {
                try {
                    if (jid.isEmpty()) {
                        jid = server.link("us", connector);
                        keys();
                    } else {
                        connector.event(0, "connected");
                    }
                    check(name + " is the same device", connector.ok("status", "{}").getAsJsonObject().get("jid").getAsString().equals(jid), connector.ok("status", "{}"));
                    write(name);
                    for (var id : written) {
                        if (all.contains(id)) continue;
                        var line = TryBoth.last(connector, id);
                        check(id + " is readable", line.toString().contains(id + " "), line);
                    }
                    for (var chat : List.of(ANNA, GROUP + "@g.us", "1999000001" + (strangers % 8 + 1) + "@s.whatsapp.net")) {
                        for (var i = 0; i < 2; i++) {
                            var before = server.lines.size();
                            var id = connector.ok("send.text", "{chat:'" + chat + "',text:'from " + name + "'}").getAsJsonObject().get("id").getAsString();
                            for (var reader : chat.startsWith(GROUP) ? List.of("anna", "ben") : List.of(chat.equals(ANNA) ? "anna" : "new" + (strangers % 8 + 1))) {
                                var got = server.lines.await(before, "message at " + reader, line -> line.has("name") && line.get("name").getAsString().equals(reader) && line.get("id").getAsString().equals(id));
                                check(reader + " reads " + name, got.toString().contains("from " + name), got);
                            }
                        }
                    }
                    names(name, connector);
                } finally {
                    synchronized (connector.all) {
                        connector.all.stream().filter(line -> line.has("event") && line.get("event").getAsString().equals("message") && !TryBoth.keyOnly(line.getAsJsonObject("data")))
                                .forEach(line -> all.add(line.getAsJsonObject("data").get("id").getAsString()));
                    }
                }
            }
            System.out.println(name + " done, messages " + (letters - from));
        }
    }

    private static void keys() throws Exception {
        server.tell("{do:say,name:'us',chat:'us',id:'KEYS',type:'text',time:1766500000,attrs:{category:'peer',push_priority:'high'},body:{protocolMessage:{type:'APP_STATE_SYNC_KEY_SHARE',"
                + "appStateSyncKeyShare:{keys:[{keyID:{keyID:'AAEAAAAB'},keyData:{keyData:'" + "QUFB".repeat(10) + "QUE=',fingerprint:{rawID:77,currentIndex:0,deviceIndexes:[0]},timestamp:'" + System.currentTimeMillis() + "'}}]}}}}");
        Thread.sleep(1500);
    }

    /** The name the last owner gave is known to this one, and it can give a new one. */
    private static void names(String name, Lines connector) throws Exception {
        var last = "";
        if (!saved.isEmpty()) {
            for (var i = 0; i < 20 && !last.contains(saved); i++, Thread.sleep(300)) last = connector.ok("contacts", "{}").toString();
            check(name + " knows the name " + saved, last.contains(saved), last);
        }
        saved = "Anna of " + name.replace(' ', '-');
        var answer = connector.ask("contact.save", "{jid:'" + ANNA + "',name:'" + saved + "'}");
        check(name + " saves a name", answer.get("ok").getAsBoolean(), answer);
        var pinned = connector.ask("chat.pin", "{chat:'" + ANNA + "',pinned:" + (letters % 2 == 0) + "}");
        check(name + " pins", pinned.get("ok").getAsBoolean(), pinned);
        Thread.sleep(500);
    }
}
