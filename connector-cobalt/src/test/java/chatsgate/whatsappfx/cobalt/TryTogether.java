package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Memory of two numbers in one Java against two of their own: linked, given the same past, left alone. Arguments: chats per part, parts. */
public final class TryTogether {
    private static final List<String> NAMES = List.of("us", "anna");

    public static void main(String[] args) throws Exception {
        var chats = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        var parts = args.length > 1 ? Integer.parseInt(args[1]) : 3;
        if (args.length < 3) run(false, chats, parts);
        run(true, chats, parts);
        System.exit(0);
    }

    private static void run(boolean together, int chats, int parts) throws Exception {
        var dir = Files.createTempDirectory("standin");
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            var env = Map.of("WA_STANDIN", server.address, "WHATSAPPFX_DB_KEY", "5a".repeat(32));
            var started = new ArrayList<Lines>();
            for (var i = 0; i < (together ? 1 : 2); i++) {
                var home = Files.createDirectories(dir.resolve("h" + i));
                var command = MainAtStandIn.command(home, server.certificate, "--store", home.resolve("a.db").toString(), "--spool", home.resolve("spool").toString());
                command.add(1, "-Xms8m"); // as installed
                if (together) command.set(command.indexOf(MainAtStandIn.class.getName()), Two.class.getName());
                started.add(new Lines("java", command, env));
            }
            for (var i = 0; i < 2; i++) server.link(NAMES.get(i), started.get(together ? 0 : i));
            for (var part = 0; part < parts; part++) { // both at once: the most they can need
                for (var one : started) synchronized (one.all) { one.all.clear(); }
                var last = "m" + part + "_" + (chats - 1) + "_19";
                var body = TrySize.part(part, chats, parts);
                for (var name : NAMES) server.tell("{do:history,name:" + name + ",id:'H" + part + "',body:" + body + "}");
                for (var one : started) one.await(0, "the end of part " + part + " for all", new java.util.function.Predicate<JsonObject>() {
                    private int left = together ? 2 : 1;

                    @Override
                    public boolean test(JsonObject line) { return Lines.isMessage(line, last) && --left == 0; }
                });
            }
            Thread.sleep(4000);
            for (var one : started) System.out.println((together ? "both in one: " : "one alone:   ") + TrySize.memory(one));
            for (var one : started) new ProcessBuilder("jcmd", String.valueOf(one.process.pid()), "GC.run").start().waitFor();
            Thread.sleep(500);
            for (var one : started) System.out.println((together ? "both in one, after a collection: " : "one alone, after a collection:   ") + TrySize.memory(one));
            for (var one : started) one.close();
        }
    }

    /** Two sessions in one Java: the first pair.qr is for the first, the next for the second. */
    public static final class Two {
        public static void main(String[] args) throws Exception {
            MainAtStandIn.closeOff();
            Out.takeOver();
            var options = List.of(args);
            var store = options.get(options.indexOf("--store") + 1);
            var key = HexFormat.of().parseHex(System.getenv("WHATSAPPFX_DB_KEY"));
            var sessions = new ArrayDeque<Session>();
            for (var name : NAMES) sessions.add(new Session(new Out(null), Session.folder(store + name), Path.of(store + name + "-spool"), key, new Session.Wishes("whatsappfx", true, 3650, 10240), false));
            Session.started.add(sessions.peek());
            new Out(null).event("ready", new JsonObject());
            var in = new BufferedReader(new InputStreamReader(System.in));
            for (String line; (line = in.readLine()) != null; ) {
                var request = JsonParser.parseString(line).getAsJsonObject();
                var commands = new Commands(sessions.remove());
                Thread.startVirtualThread(() -> commands.handle(request.get("id").getAsString(), request.get("cmd").getAsString(), new JsonObject()));
            }
            System.exit(0);
        }
    }
}
