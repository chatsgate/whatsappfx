package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Two numbers in one Java: they write to each other, one is closed and opened again while the other goes on, one that cannot be opened disturbs nobody. */
public final class TryMany {
    static int bad;

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("standin");
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            var home = Files.createDirectories(dir.resolve("h"));
            var many = new Lines("java", MainAtStandIn.command(home, server.certificate, "--many"), Map.of("WA_STANDIN", server.address));
            open(many, home, "a");
            open(many, home, "b");
            link(server, many, "us", "a");
            link(server, many, "anna", "b");
            send(many, "a", "b", "19990000002", "first");
            send(many, "b", "a", "19990000001", "back");

            var from = many.size();
            line(many, "b", "\"close\":true");
            of(many, from, "b", "closed");
            judge("b closed, a answers: " + ask(many, "a", "status", "{}").get("ok"), true);
            server.say("us", "anna", "W1", "text", "{conversation:'while b was closed'}");
            from = many.size();
            open(many, home, "b");
            many.await(from, "waited", line -> line.get("number").getAsString().equals("b") && Lines.isMessage(line, "W1"));
            judge("b opened again got what waited", true);
            send(many, "a", "b", "19990000002", "again");

            from = many.size();
            line(many, "c", "\"open\":[\"--store\",\"" + home.resolve("c.db").toString().replace('\\', '/') + "\"],\"key\":\"zz\"");
            judge("one that cannot be opened: " + of(many, from, "c", "closed"), true);
            send(many, "b", "a", "19990000001", "still here");

            // the server says nothing to b: all its places are taken by questions that wait, and more wait behind them
            server.tell("{do:quiet,id:'w:g2'}");
            for (var i = 0; i < 6; i++) line(many, "b", "\"id\":\"stuck" + i + "\",\"cmd\":\"groups\",\"args\":{}");
            Thread.sleep(500);
            from = many.size();
            var asked = System.nanoTime();
            line(many, "b", "\"close\":true");
            line(many, "b", "\"open\":[\"--store\",\"" + home.resolve("b").toString().replace('\\', '/') + ".db\",\"--spool\",\"" + home.resolve("b-spool").toString().replace('\\', '/') + "\",\"--calls=live\"],\"key\":\"" + "5a".repeat(32) + "\"");
            ask(many, "a", "status", "{}");
            judge("a answers while b is stuck and closes: " + (System.nanoTime() - asked) / 1_000_000 + " ms", System.nanoTime() - asked < 1_000_000_000L);
            of(many, from, "b", "closed");
            var took = (System.nanoTime() - asked) / 1_000_000;
            judge("b closed although it was stuck: " + took + " ms", took < 3000); // the app waits 3 s, then ends the whole Java
            of(many, from, "b", "connected");
            send(many, "a", "b", "19990000002", "after it was stuck");
            from = many.size();
            many.in.close();
            judge("ends by itself: " + many.process.waitFor(8, java.util.concurrent.TimeUnit.SECONDS), !many.process.isAlive());
            Files.writeString(Path.of("log-many.txt"), many.log);
        } catch (Throwable error) {
            System.out.println(error);
            bad++;
        }
        System.out.println(bad == 0 ? "GOOD" : "FAILED");
        System.exit(0);
    }

    static void line(Lines many, String number, String rest) throws IOException {
        many.in.write("{\"number\":\"" + number + "\"," + rest + "}\n");
        many.in.flush();
    }

    static JsonObject of(Lines many, int from, String number, String what) throws Exception {
        return many.await(from, number + " " + what, line -> line.get("number").getAsString().equals(number) && (line.has(what) || line.has("event") && line.get("event").getAsString().equals(what)));
    }

    static void open(Lines many, Path home, String number) throws Exception {
        var from = many.size();
        var path = home.resolve(number).toString().replace('\\', '/');
        line(many, number, "\"open\":[\"--store\",\"" + path + ".db\",\"--spool\",\"" + path + "-spool\",\"--calls=live\"],\"key\":\"" + "5a".repeat(32) + "\"");
        of(many, from, number, "ready");
    }

    static JsonObject ask(Lines many, String number, String cmd, String args) throws Exception {
        var id = String.valueOf(++many.ids);
        var from = many.size();
        line(many, number, "\"id\":\"" + id + "\",\"cmd\":\"" + cmd + "\",\"args\":" + JsonParser.parseString(args));
        var answer = many.await(from, "answer to " + cmd, line -> line.has("id") && line.get("id").getAsString().equals(id));
        if (!answer.get("number").getAsString().equals(number) || !answer.get("ok").getAsBoolean()) throw new AssertionError(answer.toString());
        return answer;
    }

    static void link(StandIn server, Lines many, String person, String number) throws Exception {
        var from = many.size();
        ask(many, number, "pair.qr", "{}");
        var code = of(many, from, number, "qr").getAsJsonObject("data").get("code").getAsString();
        server.tell("{do:scan,name:'%s',code:'%s'}".formatted(person, code));
        of(many, from, number, "connected");
    }

    static void send(Lines many, String from, String to, String number, String text) throws Exception {
        var at = many.size();
        ask(many, from, "send.text", "{chat:'" + number + "@s.whatsapp.net',text:'" + text + "'}");
        many.await(at, text, line -> line.get("number").getAsString().equals(to) && line.toString().contains(text) && line.has("event") && line.get("event").getAsString().equals("message"));
        judge(from + " to " + to + ": " + text, true);
    }

    static void judge(String what, boolean good) {
        if (!good) bad++;
        System.out.println((good ? "ok   " : "BAD  ") + what);
    }
}
