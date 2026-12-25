package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * The first start after 0.3.16: a login that the connector in Go left is taken over by itself, for several numbers at once, and in each case that can go wrong.
 * People write while nobody is there; nothing of it may be lost, and nobody may be asked to link again.
 */
public final class TryFirstMove {
    private static final String KEY = "5a".repeat(32), OTHER = "5b".repeat(32), ANNA = "19990000002@s.whatsapp.net", ENCRYPTED = "whatsmeow.enc.db";
    private static int good, bad, letters;
    private static StandIn server;
    private static Path dir;

    public static void main(String[] args) throws Exception {
        dir = Files.createTempDirectory("firstmove");
        try (var made = new StandIn(dir)) {
            server = made;
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.person("two", "19990000003", "800000000000003", "Second");
            try {
                if (Boolean.getBoolean("only.kills")) {
                    killed("one", byGo("us", "one", KEY));
                    System.out.println("good " + good + ", bad " + bad);
                    System.exit(0);
                }
                if (System.getProperty("only.big") != null) {
                    big("big", byGo("us", "big", null));
                    System.out.println("good " + good + ", bad " + bad);
                    System.exit(0);
                }
                never();
                var jid = byGo("us", "one", KEY);
                var second = byGo("two", "two", KEY);
                refused("one", OTHER, "recovery code");
                refused("one", KEY, "The disk is full", "-Dwfx.move.spare=" + (1L << 60));
                inUse("one");
                killed("one", jid);
                both(jid, second);
                loggedOut("one");
                var plain = byGo("us", "plain", null);
                plainFile("plain", plain);
            } catch (Throwable error) {
                bad++;
                System.out.println("STOPPED: " + error + "\n" + Arrays.stream(error.getStackTrace()).filter(each -> each.getClassName().contains("TryFirst")).findFirst().orElse(null));
            }
        }
        System.out.println("good " + good + ", bad " + bad);
        System.exit(0);
    }

    private static void check(String what, boolean fits, Object seen) {
        if (fits) good++;
        else {
            bad++;
            System.out.println("BAD " + what + ": " + Lines.cut(String.valueOf(seen)));
        }
    }

    private static Path home(String name) { return dir.resolve(name + "/session"); }

    private static List<String> store(String name) throws IOException {
        Files.createDirectories(home(name));
        return List.of("--store", home(name).resolve("whatsmeow.db").toString(), "--spool", dir.resolve(name + "/spool").toString());
    }

    private static Map<String, String> env(String key) { return key == null ? Map.of("WA_STANDIN", server.address) : Map.of("WA_STANDIN", server.address, "WHATSAPPFX_DB_KEY", key); }

    private static Lines java(String name, String key, String... flags) throws Exception {
        var command = MainAtStandIn.command(dir, server.certificate, store(name).toArray(String[]::new));
        if (List.of(flags).toString().contains("-Xmx")) command.removeIf(each -> each.startsWith("-Xmx"));
        for (var flag : flags) {
            if (flag.startsWith("--")) command.add(flag);
            else command.add(1, flag);
        }
        return new Lines("java", command, env(key));
    }

    private static Lines go(String name, String key) throws Exception {
        var command = new ArrayList<>(List.of(System.getProperty("wfx.go")));
        command.addAll(store(name));
        return new Lines("go", command, env(key));
    }

    /** A number as 0.3.16 leaves it: linked, with a conversation, and closed. */
    private static String byGo(String person, String name, String key) throws Exception {
        try (var go = go(name, key)) {
            var jid = server.link(person, go);
            read(go, write(person));
            send(go, "from go");
            return jid;
        }
    }

    private static String write(String to) throws Exception {
        var id = "F" + ++letters;
        server.say("anna", to, id, "text", "{conversation:'" + id + " text'}");
        return id;
    }

    private static void read(Lines connector, String id) throws Exception { check(id + " is readable", TryBoth.last(connector, id).toString().contains(id + " text"), TryBoth.last(connector, id)); }

    private static void send(Lines connector, String text) throws Exception {
        var before = server.lines.size();
        var id = connector.ok("send.text", "{chat:'" + ANNA + "',text:'" + text + "'}").getAsJsonObject().get("id").getAsString();
        var got = server.lines.await(before, "message at anna", line -> line.has("name") && line.get("name").getAsString().equals("anna") && line.get("id").getAsString().equals(id));
        check("anna reads " + text, got.toString().contains(text), got);
    }

    private static boolean told(Lines connector, String event) {
        synchronized (connector.all) {
            return connector.all.stream().anyMatch(line -> line.has("event") && line.get("event").getAsString().equals(event));
        }
    }

    private static boolean moved(String name) { return Files.exists(Session.idFile(Session.folder(home(name).resolve("whatsmeow.db").toString()))); }

    /** It starts, but as a number that is not linked, says why, and leaves the old login as it was. */
    private static void refused(String name, String key, String words, String... flags) throws Exception {
        var before = Files.readAllBytes(home(name).resolve(ENCRYPTED));
        try (var java = java(name, key, flags)) {
            var status = java.event(0, "ready");
            check(name + " is not linked", status.get("needsPairing").getAsBoolean(), status);
            var why = java.event(0, "movefailed").get("text").getAsString();
            check(name + " is told why", why.contains(words) && why.contains("untouched"), why);
            check(name + " still answers", java.ok("status", "{}").isJsonObject(), "");
        }
        check(name + " keeps the old login", Arrays.equals(before, Files.readAllBytes(home(name).resolve(ENCRYPTED))) && !moved(name), "");
    }

    private static void never() throws Exception {
        try (var java = java("new", KEY)) {
            check("a new number asks to be linked", java.event(0, "ready").get("needsPairing").getAsBoolean(), "");
            check("and no move is told", !told(java, "moving") && !told(java, "movefailed"), java.all);
        }
        try (var go = go("opened", KEY)) { // the app made its store, but nobody linked it
            go.event(0, "ready");
        }
        try (var java = java("opened", KEY)) {
            check("a store that was never linked is no login", java.event(0, "ready").get("needsPairing").getAsBoolean() && !told(java, "moving") && !told(java, "movefailed"), java.all);
        }
    }

    /** The app before it is just ending: waited for. One that stays is told. */
    private static void inUse(String name) throws Exception {
        try (var file = FileChannel.open(home(name).resolve(ENCRYPTED), StandardOpenOption.WRITE)) {
            var lock = file.tryLock(0x40000000L, 512, false);
            try (var java = java(name, KEY, "-Dwfx.move.wait=1000")) {
                var why = java.event(0, "movefailed").get("text").getAsString();
                check("a login in use is told", why.contains("Another program"), why);
            }
            check("and not moved", !moved(name), "");
            lock.release();
        }
    }

    /** Stopped at any moment, the next start finishes it. */
    private static void killed(String name, String jid) throws Exception {
        var random = new Random(5);
        var saved = dir.resolve("saved");
        copy(home(name), saved);
        var ends = new TreeMap<String, Integer>();
        for (var i = 0; i < Integer.getInteger("kills", 6); i++) {
            clear(home(name));
            copy(saved, home(name));
            var java = java(name, KEY, "--connect=false");
            java.event(0, "moving");
            if (i % 2 == 0) Thread.sleep(random.nextInt(1400));
            else { // just when the old login goes aside, and a moment later
                for (var end = System.nanoTime() + 20_000_000_000L; Files.exists(home(name).resolve(ENCRYPTED)) && System.nanoTime() < end; ) Thread.onSpinWait();
                Thread.sleep(random.nextInt(12));
            }
            java.process.destroyForcibly().waitFor();
            var old = Files.exists(home(name).resolve(ENCRYPTED));
            ends.merge(old ? "still Go's" : moved(name) ? "moved" : "in between", 1, Integer::sum);
            try (var again = java(name, KEY, "--connect=false")) { // offline, so the same copy can be used once more
                var status = again.event(0, "ready");
                check("a stopped move is finished", status.get("loggedIn").getAsBoolean() && status.get("jid").getAsString().equals(jid), status);
                check("without a word of failure", !told(again, "movefailed"), again.all);
            }
        }
        System.out.println("stopped when: " + ends);
        clear(home(name));
        copy(saved, home(name));
    }

    private static void both(String jid, String second) throws Exception {
        var one = write("us");
        var two = write("two");
        var begin = System.nanoTime();
        try (var a = java("one", KEY); var b = java("two", KEY)) {
            for (var each : List.of(Map.entry(a, jid), Map.entry(b, second))) {
                each.getKey().event(0, "connected");
                check("the same device", each.getKey().ok("status", "{}").getAsJsonObject().get("jid").getAsString().equals(each.getValue()), "");
            }
            System.out.println("two numbers moved and online after " + (System.nanoTime() - begin) / 1_000_000 + " ms");
            read(a, one);
            read(b, two);
            send(a, "from java");
            send(b, "from java two");
        }
        var later = write("us");
        try (var a = java("one", KEY)) {
            a.event(0, "connected");
            check("the second start moves nothing", !told(a, "moving"), a.all);
            read(a, later);
        }
        check("the old login is kept aside", Files.exists(home("one").resolve(ENCRYPTED + ".at-cobalt")) && !Files.exists(home("one").resolve(ENCRYPTED)), "");
    }

    /** After a logout the copy that was kept must not come back as a login. */
    private static void loggedOut(String name) throws Exception {
        try (var java = java(name, KEY)) {
            java.event(0, "connected");
            java.ok("logout", "{}");
            java.event(0, "session.reset");
        }
        try (var java = java(name, KEY)) {
            check("after a logout it asks to be linked", java.event(0, "ready").get("needsPairing").getAsBoolean() && !told(java, "moving"), java.all);
        }
        check("the copy is out of date", Files.exists(home(name).resolve(ENCRYPTED + ".out-of-date")), "");
    }

    /** A login from before the encryption. */
    private static void plainFile(String name, String jid) throws Exception {
        var id = write("us");
        try (var java = java(name, KEY)) {
            java.event(0, "connected");
            check("the same device", java.ok("status", "{}").getAsJsonObject().get("jid").getAsString().equals(jid), "");
            read(java, id);
        }
    }

    /** Far larger than any real one: thousands of people, groups and names, moved with the memory the app has. {@code only.big} names the program sqlite3. */
    private static void big(String name, String jid) throws Exception {
        var more = """
                with recursive n(i) as (select 1 union all select i + 1 from n where i < 60000)
                  insert into whatsmeow_lid_map select 700000000000 + i, 19980000000 + i from n;
                insert into whatsmeow_contacts (our_jid, their_jid, first_name, full_name, push_name) select (select jid from whatsmeow_device), pn || '@s.whatsapp.net', 'First', 'First Last ' || pn, 'Push ' || pn from whatsmeow_lid_map where lid > 700000000000 and lid < 700000999999;
                insert into whatsmeow_sessions select our_jid, m.lid || '_1:0', session from (select * from whatsmeow_sessions limit 1), whatsmeow_lid_map m where m.lid between '700000000001' and '700000010000';
                insert into whatsmeow_identity_keys select our_jid, m.lid || '_1:0', identity from (select * from whatsmeow_identity_keys limit 1), whatsmeow_lid_map m where m.lid between '700000000001' and '700000010000';
                insert into whatsmeow_message_secrets select our_jid, m.pn || '@s.whatsapp.net', m.pn || '@s.whatsapp.net', 'SECRET' || k.i, randomblob(32) from (select jid as our_jid from whatsmeow_device), whatsmeow_lid_map m, (select 1 as i union select 2 union select 3 union select 4 union select 5) k;
                """;
        var process = new ProcessBuilder(System.getProperty("only.big"), "-bail", home(name).resolve("whatsmeow.db").toString()).redirectErrorStream(true).start();
        try (var out = process.getOutputStream()) {
            out.write(more.getBytes());
        }
        var said = new String(process.getInputStream().readAllBytes());
        check("the large login is made", process.waitFor() == 0, said);
        try (var go = go(name, KEY)) { // it encrypts the plain file at its start
            go.event(0, "connected");
        }
        System.out.println("the login has " + (Files.size(home(name).resolve(ENCRYPTED)) >> 20) + " MB");
        var id = write("us");
        try (var java = java(name, KEY, "-Xmx384m")) {
            var from = System.nanoTime();
            for (var tries = 0; !told(java, "connected") && tries < 600 && java.process.isAlive(); tries++) Thread.sleep(200);
            System.out.println("moved and online after " + (System.nanoTime() - from) / 1_000_000 + " ms\n" + java.log.toString().lines().filter(line -> line.contains("taken over")).findFirst().orElse(java.log.toString()));
            check("the same device", java.ok("status", "{}").getAsJsonObject().get("jid").getAsString().equals(jid), "");
            read(java, id);
            send(java, "from the large one");
            check("a name of it is there", java.ok("contacts", "{}").toString().contains("Push 19980059999"), "");
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        try (var files = Files.walk(from)) {
            for (var each : files.toList()) {
                var target = to.resolve(from.relativize(each).toString());
                if (Files.isDirectory(each)) Files.createDirectories(target);
                else Files.copy(each, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static void clear(Path folder) throws IOException {
        try (var files = Files.walk(folder)) {
            for (var each : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(each);
        }
    }
}
