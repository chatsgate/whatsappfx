package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.util.*;

/** The beginning and the end of a link: a code typed into the phone, a link the phone removes, a logout from here, and linking again after each. */
public final class TryLinks {
    public static void main(String[] args) throws Exception {
        var parts = new LinkedHashMap<String, Pair.Life>();
        parts.put("code asked for wrongly", pair -> {
            for (var phone : List.of("''", "'12345'", "'0123456789'")) both(pair, "pair.code", "{phone:" + phone + "}");
        });
        parts.put("linked by a typed code", TryLinks::typed);
        parts.put("asked again while linked", pair -> { for (var cmd : List.of("pair.qr", "pair.code")) both(pair, cmd, "{phone:'19990000001'}"); });
        parts.put("removed by the phone", pair -> {
            var from = pair.now();
            for (var each : pair.both) pair.server.tell("{do:unlink,jid:'" + pair.jid(each) + "'}");
            pair.each(from, "session.reset");
            pair.compare("removed by the phone", from);
            both(pair, "send.text", "{chat:'19990000002@s.whatsapp.net',text:'x'}");
        });
        parts.put("linked by picture after it", pair -> {
            for (var each : pair.both) pair.server.link("us", each);
            pair.server.say("anna", "us", "L1", "text", "{conversation:'welcome back'}");
            for (var each : pair.both) each.message("L1");
        });
        parts.put("removed while away", pair -> {
            var from = pair.now();
            var jids = new ArrayList<String>();
            for (var each : pair.both) {
                jids.add(pair.jid(each));
                each.ok("disconnect", "{}");
            }
            for (var jid : jids) pair.server.tell("{do:unlink,jid:'" + jid + "'}");
            for (var each : pair.both) each.ok("connect", "{}");
            pair.each(from, "session.reset");
            pair.compare("removed while away", from);
        });
        parts.put("logout", pair -> {
            typed(pair);
            var from = pair.now();
            var before = pair.server.lines.size();
            both(pair, "logout", "{}");
            for (var i = 1; i <= 2; i++) {
                var many = i;
                pair.server.lines.await(before, "removal " + i, _ -> pair.server.lines.all.subList(before, pair.server.lines.all.size()).stream().filter(line -> line.toString().contains("\"removed\"")).count() >= many);
            }
            Thread.sleep(300);
            pair.compare("logout", from);
            both(pair, "logout", "{}");
        });
        Pair.run(parts, args);
    }

    /** One after another: the phone has one code at a time. */
    private static void typed(Pair pair) throws Exception {
        var from = pair.now();
        for (var each : pair.both) {
            var code = each.ok("pair.code", "{phone:'+1 999 000-0001'}").getAsJsonObject().get("code").getAsString();
            if (!code.matches("[0-9A-Z]{4}-[0-9A-Z]{4}")) throw new AssertionError(each.name + " shows " + code);
            pair.server.tell("{do:type,name:us,code:'" + code + "'}");
            each.event(from.get(each), "connected");
        }
        pair.compare("linked by a typed code", from);
    }

    private static void both(Pair pair, String cmd, String args) throws Exception {
        var answers = new ArrayList<JsonObject>();
        for (var each : pair.both) {
            var answer = each.ask(cmd, args);
            answer.remove("id");
            answers.add(answer);
        }
        TryBoth.compare(cmd + " " + args, answers.get(0), answers.get(1));
    }
}
