package chatsgate.whatsappfx.cobalt;

import java.nio.file.*;
import java.util.*;

/**
 * Status updates that waited at the server: they come in a stanza of their own name and have to be acknowledged under it, or the server never says that all
 * was delivered, and what is sent meanwhile waits for that (real numbers, 25 December 2026).
 */
public final class TryStatus {
    public static void main(String[] args) throws Exception {
        var bad = 0;
        var waiting = args.length > 0 ? Integer.parseInt(args[0]) : 3;
        var dir = Files.createTempDirectory("standin");
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.tell("{do:group,id:'120363000000000001',name:'Test group',members:[anna,us]}");
            var command = MainAtStandIn.command(dir, server.certificate, "--store", dir.resolve("a.db").toString(), "--spool", dir.resolve("spool").toString());
            var env = Map.of("WA_STANDIN", server.address);
            try (var first = new Lines("java", command, env)) {
                server.link("us", first);
                Thread.sleep(1000);
            }
            for (var i = 0; i < waiting; i++) server.tell("{do:say,name:'anna',chat:'120363000000000001',id:'S" + i + "',type:'text',time:1766500000,attrs:{stanza:'status'},body:{conversation:'a status " + i + "'}}");
            try (var again = new Lines("java", command, env)) {
                again.event(0, "connected");
                var begin = System.nanoTime();
                try {
                    again.ok("send.text", "{chat:'19990000002@s.whatsapp.net',text:'right after'}");
                } catch (Throwable late) {
                    System.out.println("not answered: " + late.toString().lines().findFirst().orElse(""));
                }
                var ms = (System.nanoTime() - begin) / 1_000_000;
                if (ms > 10_000) bad++;
                System.out.println((ms > 10_000 ? "BAD  " : "ok   ") + "a message sent right after the start took " + ms + " ms");
                for (var i = 0; i < waiting; i++) {
                    var id = "S" + i;
                    var here = false;
                    synchronized (again.all) { here = again.all.stream().anyMatch(line -> Lines.isMessage(line, id)); }
                    if (!here) bad++;
                    System.out.println((here ? "ok   " : "BAD  ") + "status " + i + " arrived");
                }
            }
        }
        System.out.println(bad == 0 ? "GOOD" : "FAILED");
        System.exit(0);
    }
}
