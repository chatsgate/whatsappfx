package chatsgate.whatsappfx.cobalt;

import com.google.gson.JsonObject;

import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Memory and start of both connectors with a large history: linked, given the past in parts, left alone, started again three times, once more
 * on a slow line. One after the other, so that they do not disturb each other's numbers. Arguments: go or java, then chats per part and parts.
 */
public final class TrySize {
    private static final int MESSAGES = 20;

    public static void main(String[] args) throws Exception {
        var java = args[0].equals("java");
        var chats = args.length > 1 ? Integer.parseInt(args[1]) : 200;
        var parts = args.length > 2 ? Integer.parseInt(args[2]) : 10;
        var dir = Files.createTempDirectory("standin");
        var relay = args.length > 3 ? new Relay() : null; // the training run also makes a call
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.tell("{do:prop,id:'9435',name:'1'}");
            var env = Map.of("WA_STANDIN", server.address, "WHATSAPPFX_DB_KEY", "5a".repeat(32), "WA_RELAY", relay == null ? "" : relay.certificate);
            var command = new ArrayList<String>();
            if (java) {
                command.addAll(MainAtStandIn.command(dir, server.certificate));
                command.addAll(1, List.of(System.getProperty("vm", "-Xmx400m").split(" ")));
                command.remove(1 + System.getProperty("vm", "-Xmx400m").split(" ").length); // its own -Xmx
            } else command.add(System.getProperty("wfx.go"));
            command.addAll(List.of("--store", dir.resolve("s/whatsmeow.db").toString(), "--spool", dir.resolve("spool").toString()));
            if (relay != null) command.add("--calls=live");
            Files.createDirectories(dir.resolve("s"));
            try (var one = new Lines(args[0], command, env)) {
                server.link("us", one);
                Thread.sleep(3000);
                System.out.println("linked       " + memory(one));
                var start = System.nanoTime();
                for (var part = 0; part < parts; part++) {
                    server.tell("{do:history,name:us,id:'H" + part + "',body:" + part(part, chats, parts) + "}");
                    var last = "m" + part + "_" + (chats - 1) + "_" + (MESSAGES - 1);
                    one.message(last);
                    synchronized (one.all) { one.all.clear(); } // this process need not keep them
                }
                System.out.println("history      " + memory(one) + ", " + chats * parts * MESSAGES + " messages in " + (System.nanoTime() - start) / 1_000_000 + " ms");
                Thread.sleep(3000);
                System.out.println("3 s later    " + memory(one));
                if (System.getProperty("vm", "").contains("NativeMemoryTracking")) for (var ask : List.of("VM.native_memory summary scale=MB", "GC.run", "GC.heap_info", "GC.class_histogram")) {
                    var words = new ArrayList<>(List.of("jcmd", String.valueOf(one.process.pid())));
                    words.addAll(List.of(ask.split(" ")));
                    var text = new String(new ProcessBuilder(words).start().getInputStream().readAllBytes());
                    System.out.println(text.lines().filter(line -> !line.isBlank()).limit(ask.contains("histogram") ? 22 : 80).collect(Collectors.joining("\n")));
                }
                System.out.println("after a collection " + memory(one));
                if (relay != null) call(server, one, relay, dir);
            }
            if (relay != null) relay.process.destroy();
            if (args.length > 3) System.exit(0); // only to write a start cache (-Dbye=60, -XX:AOTCacheOutput in -Dvm)
            for (var time = 0; time < 4; time++) {
                if (time == 3) server.tell("{do:slow,time:200}");
                var id = "W" + time;
                server.say("anna", "us", id, "text", "{conversation:'waited'}");
                var before = server.lines.size();
                var start = System.nanoTime();
                try (var one = new Lines(args[0], command, env)) {
                    one.event(0, "ready");
                    var ready = (System.nanoTime() - start) / 1_000_000;
                    one.event(0, "connected");
                    var up = (System.nanoTime() - start) / 1_000_000;
                    one.message(id);
                    var got = (System.nanoTime() - start) / 1_000_000;
                    if (time > 0) Thread.sleep(3000);
                    System.out.println((time == 3 ? "slow line    " : "started      ") + "ready " + ready + ", connected " + up + ", first message " + got + " ms; " + (time > 0 ? memory(one) : ""));
                }
                if (time == 3) synchronized (server.lines.all) {
                    System.out.println("asked: " + server.lines.all.subList(before, server.lines.all.size()).stream().filter(line -> line.toString().contains("\"asked\"")).map(line -> line.get("what").getAsString()).toList());
                }
            }
            try (var files = Files.walk(dir.resolve("s"))) {
                System.out.println("on disk " + files.filter(Files::isRegularFile).mapToLong(file -> file.toFile().length()).sum() / 1024 + " KB");
            }
        }
        System.exit(0);
    }

    private static void call(StandIn server, Lines one, Relay relay, Path dir) throws Exception {
        server.tell("{do:relays,body:[{name:'one',caller:" + relay.ports.get(0) + ",callee:" + relay.ports.get(1) + ",rtt:20}]}");
        var log = new StringBuffer();
        try (var other = TryTalk.connector("go", dir, "b", server, relay)) {
            server.link("anna", other);
            new Conversation(server, new Phone(one, "us", "19990000001", 300), new Phone(other, "anna", "19990000002", 180), log, null).all(3);
        } catch (Exception failed) {
            System.out.println("the call of the training run: " + failed);
        }
        System.out.println(log);
    }

    /** What Windows says: in use now, private, and the most there ever was. */
    private static String memory(Lines one) throws Exception {
        var ask = new ProcessBuilder("powershell", "-NoProfile", "-Command", "$p=Get-Process -Id " + one.process.pid()
                + "; '{0:n0} MB in use, {1:n0} private, peak {2:n0} in use, {3:n0} private' -f ($p.WorkingSet64/1MB),($p.PrivateMemorySize64/1MB),($p.PeakWorkingSet64/1MB),($p.PeakPagedMemorySize64/1MB)").start();
        return new String(ask.getInputStream().readAllBytes()).strip();
    }

    private static String part(int part, int chats, int parts) {
        var out = new StringBuilder("{syncType:'" + (part == 0 ? "INITIAL_BOOTSTRAP" : "FULL") + "',chunkOrder:" + part + ",progress:" + 100 * (part + 1) / parts + ",conversations:[");
        for (var chat = 0; chat < chats; chat++) {
            var who = "8" + String.format("%014d", 1000 + part * chats + chat) + "@lid";
            out.append(chat > 0 ? "," : "").append("{ID:'").append(who).append("',name:'Person ").append(part * chats + chat).append("',lastMsgTimestamp:'1766400009',messages:[");
            for (var message = 0; message < MESSAGES; message++) {
                out.append(message > 0 ? "," : "").append("{message:{key:{remoteJID:'").append(who).append("',ID:'m").append(part).append('_').append(chat).append('_').append(message)
                        .append("',fromMe:").append(message % 3 == 0).append("},messageTimestamp:'").append(1766400001 + message)
                        .append("',message:{extendedTextMessage:{text:'Some words of a message of ordinary length, number ").append(message).append(", with nothing in them'}}}}");
            }
            out.append("]}");
        }
        return out.append("]}").toString();
    }
}
