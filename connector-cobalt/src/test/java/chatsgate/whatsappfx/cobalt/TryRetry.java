package chatsgate.whatsappfx.cobalt;

import com.google.gson.JsonObject;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Messages after the encryption went wrong between two connectors: stopped without warning right after a call, or a session that is lost.
 * Every message has to arrive in the end, and only the device that asked for one is sent it again.
 */
public final class TryRetry {
    private static final String GROUP = "120363000000000001", US = "19990000001", ANNA = "19990000002";

    private final String pair;
    private final StringBuffer log = new StringBuffer();
    private final Path dir = Files.createTempDirectory("standin");
    private final Relay relay = new Relay();
    private final StandIn server = new StandIn(dir);
    private Lines us, anna, second;
    private final StringBuilder before = new StringBuilder(); // the log of ours until it was stopped
    private int bad, texts;

    private TryRetry(String pair) throws Exception { this.pair = pair; }

    public static void main(String[] args) throws Exception {
        var failed = new ConcurrentLinkedQueue<String>();
        try (var two = Executors.newFixedThreadPool(2)) {
            for (var pair : args.length == 0 ? List.of("java-java", "java-go", "go-java") : List.of(args)) two.submit(() -> {
                TryRetry one = null;
                try {
                    one = new TryRetry(pair);
                    one.run();
                } catch (Throwable error) {
                    if (one != null) one.log.append("STOPPED: ").append(error.toString().lines().limit(3).toList()).append('\n');
                    failed.add(pair);
                } finally {
                    if (one != null) one.end();
                }
                if (one == null || one.bad > 0) failed.add(pair);
                if (one != null) synchronized (System.out) { System.out.println("== " + pair + "\n" + one.log); }
            });
        }
        System.out.println(failed.isEmpty() ? "GOOD" : "FAILED " + new TreeSet<>(failed));
        System.exit(0);
    }

    private void run() throws Exception {
        server.person("us", US, "800000000000001", "Ourselves");
        server.person("anna", ANNA, "800000000000002", "Anna");
        server.tell("{do:group,id:'" + GROUP + "',name:'Test group',members:[anna,us]}");
        server.tell("{do:relays,body:[{name:'one',caller:" + relay.ports.get(0) + ",callee:" + relay.ports.get(1) + ",rtt:20}]}");
        start();
        server.link("us", us);
        server.link("anna", anna);
        second = TryTalk.connector("java", dir, "second", server, relay);
        server.link("us", second);
        Thread.sleep(1000);
        both("at first");
        // each reads the other's key, so each makes a new key pair; the last one of ours must not be lost
        call(anna, us, US);
        call(us, anna, ANNA);
        call(anna, us, US);
        call(us, anna, ANNA);
        before.append(us.log);
        us.process.destroyForcibly().waitFor(); // as the app ends a connector on Windows: at once
        if (Boolean.getBoolean("share")) { // and with it every number in that Java: each is started again
            start();
            second = TryTalk.connector("java", dir, "second", server, relay);
            anna.event(0, "connected");
            second.event(0, "connected");
        } else us = TryTalk.connector(pair.split("-")[0], dir, "a", server, relay);
        us.event(0, "connected");
        Thread.sleep(500);
        send("stopped after calls", anna, us, US, "@s.whatsapp.net");
        send("stopped after calls", us, anna, ANNA, "@s.whatsapp.net");
        var asked = retries();
        judge("messages asked for again after the stop: " + asked, asked == 0);
        for (var who : List.of("a", "b")) if (pair.split("-")[who.equals("a") ? 0 : 1].equals("java")) {
            var mine = who.equals("a");
            lose(who, mine ? "800000000000002:1@lid" : "800000000000001:1@lid");
            if (mine) send("session lost", anna, us, US, "@s.whatsapp.net");
            else send("session lost", us, anna, ANNA, "@s.whatsapp.net");
        }
        var from = server.lines.size();
        send("in the group", us, anna, GROUP, "@g.us");
        send("in the group", anna, us, GROUP, "@g.us");
        // our own second device cannot read what we wrote to Anna
        lose("second", "800000000000001:1@lid");
        send("own second device", us, second, ANNA, "@s.whatsapp.net");
        kinds();
        both("at the end");
        synchronized (server.lines.all) {
            var again = server.lines.all.subList(from, server.lines.all.size()).stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("again")).count();
            judge("sent to everybody again: " + again, again == 0);
        }
    }

    /** Every kind of message, each to a device that has just lost its session with the sender. */
    private void kinds() throws Exception {
        if (!pair.endsWith("java")) return;
        var first = did(us, "send.text", "text:'to be changed'").get("id").getAsString();
        var theirs = did(anna, "send.text", "text:'to be answered'");
        Thread.sleep(300);
        var works = new LinkedHashMap<String, String>();
        works.put("reply", "text:'answer',quoteId:'" + theirs.get("id").getAsString() + "',quoteSender:'800000000000002@lid',quoteBody:{conversation:'to be answered'}");
        works.put("react", "sender:'800000000000002@lid',id:'" + theirs.get("id").getAsString() + "',emoji:'\\u2764'");
        works.put("edit", "id:'" + first + "',text:'better'");
        works.put("delete", "id:'" + first + "'");
        for (var work : works.entrySet()) {
            lose("b", "800000000000001:1@lid");
            var at = anna.size();
            var sent = did(us, work.getKey(), work.getValue());
            var came = (JsonObject) null;
            for (var end = System.nanoTime() + 6_000_000_000L; came == null && System.nanoTime() < end; Thread.sleep(20)) synchronized (anna.all) {
                came = anna.all.subList(at, anna.all.size()).stream().filter(line -> Lines.isMessage(line, sent.get("id").getAsString())).map(line -> line.getAsJsonObject("data"))
                        .filter(data -> Objects.equals(data.get("type"), sent.get("type"))).findFirst().orElse(null);
            }
            judge("session lost before " + work.getKey() + ": " + (came == null ? "LOST" : content(came)), came != null && content(came).equals(content(sent)));
        }
    }

    /** What the message says, without the details of its delivery. */
    private static String content(JsonObject data) {
        var body = data.getAsJsonObject("body").deepCopy();
        body.remove("messageContextInfo");
        if (body.has("editedMessage")) return content("text", body.getAsJsonObject("editedMessage").getAsJsonObject("message")); // the sender reports an edit in its cover
        return content(data.get("type").getAsString(), body);
    }

    private static String content(String type, JsonObject body) { return type + " " + body; }

    private JsonObject did(Lines who, String what, String how) throws Exception {
        var at = who.size();
        who.ok(what, "{chat:'" + (who == us ? ANNA : US) + "@s.whatsapp.net'," + how + "}");
        return who.await(at, "sent message", line -> line.has("event") && line.get("event").getAsString().equals("message") && line.getAsJsonObject("data").get("source").getAsString().equals("sent")).getAsJsonObject("data");
    }

    private void start() throws Exception {
        us = TryTalk.connector(pair.split("-")[0], dir, "a", server, relay);
        anna = TryTalk.connector(pair.split("-")[1], dir, "b", server, relay);
    }

    private long retries() {
        synchronized (server.lines.all) {
            return server.lines.all.stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("receipt") && line.toString().contains("\"retry\"")).count();
        }
    }

    /** One that is picked up, so that the key in it is read. */
    private void call(Lines from, Lines to, String number) throws Exception {
        int a = from.size(), b = to.size();
        var id = from.ok("call.place", "{to:'" + number + "@s.whatsapp.net'}").getAsJsonObject().get("callId").getAsString();
        to.await(b, "ringing", line -> line.toString().contains("\"ringing\""));
        to.ok("call.accept", "{callId:'" + id + "'}");
        from.await(a, "connecting", line -> line.toString().contains("\"connecting\""));
        from.ok("call.hangup", "{callId:'" + id + "'}");
        to.await(b, "ended", line -> line.toString().contains("\"ended\""));
        from.await(a, "ended", line -> line.toString().contains("\"ended\""));
    }

    private void both(String when) throws Exception {
        send(when, us, anna, ANNA, "@s.whatsapp.net");
        send(when, anna, us, US, "@s.whatsapp.net");
    }

    private void send(String when, Lines from, Lines to, String chat, String kind) throws Exception {
        var text = when + " " + ++texts;
        var at = to.size();
        var begin = System.nanoTime();
        from.ok("send.text", "{chat:'" + chat + kind + "',text:'" + text + "'}");
        var came = false;
        while (!came && System.nanoTime() - begin < 9_000_000_000L) {
            Thread.sleep(20);
            synchronized (to.all) { came = to.all.subList(at, to.all.size()).stream().anyMatch(line -> line.has("event") && line.get("event").getAsString().equals("message") && line.toString().contains(text)); }
        }
        judge(from.name + " to " + to.name + ", " + text + ": " + (came ? (System.nanoTime() - begin) / 1_000_000 + " ms" : "LOST"), came);
    }

    private void lose(String who, String device) throws Exception {
        var home = dir.resolve(who);
        Files.deleteIfExists(home.resolve("lost"));
        Files.writeString(home.resolve("lose"), device);
        for (var i = 0; i < 50 && !Files.exists(home.resolve("lost")); i++) Thread.sleep(100);
        Thread.sleep(150);
        judge(who + " lost a session it had: " + Files.readString(home.resolve("lost")), Files.readString(home.resolve("lost")).equals("true"));
    }

    private void judge(String what, boolean good) {
        if (!good) bad++;
        log.append(good ? "ok   " : "BAD  ").append(what).append('\n');
    }

    private void end() {
        for (var one : Arrays.asList(us, anna, second, server)) try {
            if (one != null) one.close();
        } catch (Exception over) {
            // already gone
        }
        relay.process.destroy();
        try {
            Files.writeString(Path.of("log-retry-" + pair + ".txt"), "== a, before the stop\n" + before + "== a\n" + (us == null ? "" : us.log) + "== b\n" + (anna == null ? "" : anna.log) + "== second\n" + (second == null ? "" : second.log) + "== server\n" + String.join("\n", server.lines.all.stream().map(Object::toString).toList()));
        } catch (java.io.IOException unwritten) {
            log.append(unwritten).append('\n');
        }
    }
}
