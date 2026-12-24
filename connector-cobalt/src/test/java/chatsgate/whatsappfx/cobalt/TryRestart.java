package chatsgate.whatsappfx.cobalt;

import java.nio.file.*;
import java.util.*;

/** A linked number is stopped and started again: it gets what came meanwhile, and stays online after every waiting time is over. */
public final class TryRestart {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("standin");
        var good = false;
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.tell("{do:prop,id:'9435',name:'1'}"); // private chats go by the hidden id
            server.tell("{do:prop,id:'13936',name:'4'}"); // how long to wait for the phone's list, 300 s in life
            var command = MainAtStandIn.command(dir, server.certificate, "--store", dir.resolve("java.db").toString());
            var env = Map.of("WA_STANDIN", server.address, "WHATSAPPFX_DB_KEY", "5a".repeat(32));
            try (var java = new Lines("java", command, env)) {
                server.link("us", java);
                server.say("anna", "us", "R1", "text", "{conversation:'before'}");
                java.message("R1");
            }
            server.say("anna", "us", "R2", "text", "{conversation:'while it was off'}");
            try (var java = new Lines("java", command, env)) {
                java.event(0, "connected");
                System.out.println("came meanwhile: " + java.message("R2").get("text"));
                Thread.sleep(7000);
                System.out.println("status after the wait: " + java.ok("status", "{}"));
                server.say("anna", "us", "R3", "text", "{conversation:'later'}");
                System.out.println("later: " + java.message("R3").get("text"));
                var before = server.lines.size();
                java.ok("send.text", "{chat:'19990000002@s.whatsapp.net',text:'answer'}");
                System.out.println("Anna got: " + server.lines.await(before, "answer", line -> line.has("name") && line.get("name").getAsString().equals("anna")));
            }
            server.tell("{do:quiet,id:'abt'}"); // the server says nothing about the feature switches
            server.say("anna", "us", "R4", "text", "{conversation:'while it was off again'}");
            var start = System.nanoTime();
            try (var java = new Lines("java", command, env)) {
                java.event(0, "ready");
                var ready = System.nanoTime();
                java.event(0, "connected");
                java.message("R4");
                var took = (System.nanoTime() - ready) / 1_000_000;
                var before = server.lines.size();
                java.ok("send.text", "{chat:'19990000002@s.whatsapp.net',text:'without switches'}");
                server.lines.await(before, "answer", line -> line.has("name") && line.get("name").getAsString().equals("anna"));
                System.out.println("without the feature switches: message " + took + " ms after ready, " + (System.nanoTime() - start) / 1_000_000 + " ms in all");
                good = took < 6000;
            } catch (Throwable error) {
                System.out.println(error);
            }
        }
        System.out.println(good ? "GOOD" : "FAILED");
        System.exit(0);
    }
}
