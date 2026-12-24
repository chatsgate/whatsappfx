package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.nio.file.Path;
import java.util.*;

/** The invented WhatsApp of the Cobalt fork (tools/whatsapp-standin), with its people. */
final class StandIn implements AutoCloseable {
    final Lines lines;
    final Path certificate;
    final String address;

    StandIn(Path folder) throws Exception {
        certificate = folder.resolve("standin.pem");
        lines = new Lines("stand-in", List.of(System.getProperty("wfx.server"), certificate.toString()), Map.of());
        var hello = lines.await(0, "port", line -> line.has("port"));
        address = hello.get("port").getAsString() + ":" + hello.get("root").getAsString();
    }

    JsonElement tell(String command) throws Exception {
        var from = lines.size();
        lines.write(JsonParser.parseString(command).getAsJsonObject());
        var answer = lines.await(from, "answer", line -> line.has("ok") || line.has("error"));
        if (answer.has("error")) throw new AssertionError("stand-in: " + answer.get("error") + " to " + command);
        return answer.get("ok");
    }

    void person(String name, String number, String lid, String push) throws Exception {
        tell("{do:person,name:'%s',number:'%s',lid:'%s',push:'%s'}".formatted(name, number, lid, push));
    }

    /** Links a connector as a new device of a person, the way a person does it, and waits until it is online. */
    String link(String person, Lines connector) throws Exception {
        var from = connector.size();
        connector.ok("pair.qr", "{}");
        var code = connector.event(from, "qr").get("code").getAsString();
        var jid = tell("{do:scan,name:'%s',code:'%s'}".formatted(person, code)).getAsString();
        connector.event(from, "connected");
        return jid;
    }

    void say(String who, String chat, String id, String type, String body) throws Exception {
        tell("{do:say,name:'%s',chat:'%s',id:'%s',type:'%s',time:%d,body:%s}".formatted(who, chat, id, type, 1766500000L, body));
    }

    JsonObject saw(int from, String what) throws Exception {
        return lines.await(from, what, line -> line.has("saw") && line.get("saw").getAsString().equals(what));
    }

    @Override
    public void close() throws Exception { lines.close(); }
}
