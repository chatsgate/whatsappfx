package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.util.*;

/** What two people do with their phones, one call after another. {@code a} always calls. */
final class Conversation {
    private final StandIn server;
    private final Phone a, b;
    private final StringBuffer log;
    private final Map<String, JsonObject> told = new LinkedHashMap<>();

    /** The folder of b when it can be made to lose its encryption session with a, else null. */
    private final java.nio.file.Path loser;

    Conversation(StandIn server, Phone a, Phone b, StringBuffer log, java.nio.file.Path loser) {
        this.loser = loser;
        this.server = server;
        this.a = a;
        this.b = b;
        this.log = log;
    }

    /** Stops at the first part that fails: the later ones would only wait. */
    Map<String, JsonObject> all(int seconds) throws Exception {
        part("talk", id -> talk(id, seconds));
        part("decline", id -> b.connector.ok("call.hangup", "{callId:'" + id + "'}"));
        part("decline by the card", id -> b.connector.ok("call.reject", "{callId:'" + id + "',from:'800000000000001@lid'}"));
        part("give up", id -> a.connector.ok("call.hangup", "{callId:'" + id + "'}"));
        callBack();
        part("muted before", id -> {
            a.connector.ok("call.mute", "{callId:'" + id + "',on:true}");
            var from = b.connector.size();
            b.talk(b.connector.ok("call.accept", "{callId:'" + id + "'}").getAsJsonObject());
            b.connector.await(from, "peerMuted", line -> line.toString().contains("\"peerMuted\":true"));
            Thread.sleep(Integer.getInteger("ring", 500));
            a.connector.ok("call.hangup", "{callId:'" + id + "'}");
        });
        lostKey();
        return told;
    }

    /** b has lost its session with a: it asks for the key of the call again, and can answer. */
    private void lostKey() throws Exception {
        if (broken || loser == null) return;
        a.seen = a.connector.size();
        b.seen = b.connector.size();
        var id = "";
        try {
            java.nio.file.Files.writeString(loser.resolve("lose"), "800000000000001:1@lid");
            for (var i = 0; i < 50 && !java.nio.file.Files.exists(loser.resolve("lost")); i++) Thread.sleep(100);
            Thread.sleep(200);
            var had = java.nio.file.Files.readString(loser.resolve("lost"));
            id = a.connector.ok("call.place", "{to:'" + b.number + "@s.whatsapp.net'}").getAsJsonObject().get("callId").getAsString();
            b.state(b.seen, "ringing");
            Thread.sleep(2500);
            b.connector.ok("call.accept", "{callId:'" + id + "'}");
            a.state(a.seen, "connecting");
            b.connector.ok("call.hangup", "{callId:'" + id + "'}");
            a.state(a.seen, "ended");
            log.append("lost key: answered, session was there before: ").append(had).append('\n');
            TryBoth.same++;
        } catch (Throwable error) {
            TryBoth.different++;
            log.append("STOPPED in lost key: ").append(error.toString().lines().findFirst().orElse("")).append('\n');
            if (!id.isEmpty()) a.connector.ask("call.hangup", "{callId:'" + id + "'}");
        }
        Thread.sleep(400);
    }

    /** The one who did not pick up calls back: what was read of the unanswered calls, or not, must not make this one unreadable. */
    private void callBack() throws Exception {
        if (broken) return;
        a.seen = a.connector.size();
        b.seen = b.connector.size();
        var id = "";
        try {
            var placed = b.connector.ok("call.place", "{to:'" + a.number + "@s.whatsapp.net'}").getAsJsonObject();
            id = placed.get("callId").getAsString();
            a.state(a.seen, "ringing");
            Thread.sleep(500);
            b.talk(placed);
            a.talk(a.connector.ok("call.accept", "{callId:'" + id + "'}").getAsJsonObject());
            b.state(b.seen, "connecting"); // not until sound: the relay here carries one conversation, for Go with Go too
            a.connector.ok("call.hangup", "{callId:'" + id + "'}");
            b.state(b.seen, "ended");
            log.append("called back: answered\n");
            TryBoth.same++;
        } catch (Throwable error) {
            TryBoth.different++;
            log.append("STOPPED in called back: ").append(error.toString().lines().findFirst().orElse("")).append('\n');
            if (!id.isEmpty()) b.connector.ask("call.hangup", "{callId:'" + id + "'}");
        }
        Thread.sleep(400);
    }

    interface Doing { void go(String id) throws Exception; }

    private JsonObject opened;
    private boolean broken;

    private void part(String name, Doing doing) throws Exception {
        if (broken) return;
        a.seen = a.connector.size();
        b.seen = b.connector.size();
        var from = server.lines.size();
        var id = "";
        try {
            opened = a.connector.ok("call.place", "{to:'" + b.number + "@s.whatsapp.net'}").getAsJsonObject();
            id = opened.get("callId").getAsString();
            b.state(b.seen, "ringing");
            Thread.sleep(500);
            var said = sent(from, "800000000000002");
            log.append(name).append(": sent by the one who is called while it rings: ").append(said).append('\n');
            if (!said.isEmpty()) TryBoth.different++;
            doing.go(id);
            a.state(a.seen, "ended");
            b.state(b.seen, "ended");
        } catch (Throwable error) {
            TryBoth.different++;
            broken = true;
            log.append("STOPPED in ").append(name).append(": ").append(error.toString().lines().findFirst().orElse("")).append('\n');
            if (!id.isEmpty()) a.connector.ask("call.hangup", "{callId:'" + id + "'}");
        }
        Thread.sleep(400);
        told.put(name + ", caller", a.news(id));
        told.put(name + ", called", b.news(id));
        log.append(name).append(": caller sent ").append(sent(from, "800000000000001")).append('\n').append(name).append(": called sent ").append(sent(from, "800000000000002")).append('\n');
    }

    private void talk(String id, int seconds) throws Exception {
        a.talk(opened);
        var begin = System.nanoTime();
        b.talk(b.connector.ok("call.accept", "{callId:'" + id + "'}").getAsJsonObject());
        a.state(a.seen, "active");
        b.state(b.seen, "active");
        log.append("both active after ").append((System.nanoTime() - begin) / 1_000_000).append(" ms\n");
        Thread.sleep(1500);
        int fromA = a.heard(), fromB = b.heard();
        Thread.sleep(seconds * 1000L);
        judge("caller hears", a.ear(fromA, b.hertz), seconds, a.map);
        judge("called hears", b.ear(fromB, a.hertz), seconds, b.map);
        a.connector.ok("call.mute", "{callId:'" + id + "',on:true}");
        b.connector.await(b.seen, "peerMuted", line -> line.toString().contains("\"peerMuted\":true"));
        Thread.sleep(700);
        var quiet = b.heard();
        Thread.sleep(1000);
        var ear = b.ear(quiet, a.hertz);
        log.append("while the caller is muted: silent %.0f of %.0f\n".formatted(ear[1], ear[0] * 10));
        if (ear[1] < Math.floor(ear[0] * 10) - 1) TryBoth.different++;
        a.connector.ok("call.mute", "{callId:'" + id + "',on:false}");
        Thread.sleep(300);
        b.connector.ok("call.hangup", "{callId:'" + id + "'}");
    }

    private void judge(String what, double[] ear, int seconds, CharSequence map) {
        log.append("%s %.1f s in %d s, silent %.0f, the other's tone %.0f%%\n".formatted(what, ear[0], seconds, ear[1], ear[2]));
        if (ear[1] > 0) log.append("  ").append(map).append('\n');
        if (ear[0] < seconds - 0.4 || ear[1] > 2 || ear[2] < 80) TryBoth.different++;
        else TryBoth.same++;
    }

    /** The call stanzas of one person since then: what, and to whom. */
    private List<String> sent(int from, String lid) {
        synchronized (server.lines.all) {
            return server.lines.all.subList(from, server.lines.all.size()).stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("call") && line.get("from").getAsString().startsWith(lid))
                    .map(line -> {
                        var attrs = line.getAsJsonObject("attrs");
                        var extra = new StringBuilder();
                        for (var name : List.of("reason", "count", "mute-state")) if (attrs.has(name)) extra.append(' ').append(name).append('=').append(attrs.get(name).getAsString());
                        for (var part : line.getAsJsonArray("parts")) if (part.getAsJsonObject().get("tag").getAsString().equals("destination")) extra.append(" named ").append(part.getAsJsonObject().getAsJsonArray("parts").size());
                        return line.get("what").getAsString() + extra + (line.get("to").getAsString().contains(":") ? " to the device" : "");
                    }).toList();
        }
    }
}
