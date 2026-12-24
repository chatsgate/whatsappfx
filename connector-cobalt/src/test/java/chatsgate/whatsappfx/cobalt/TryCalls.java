package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.util.*;

/** What the app hears of calls, and what goes back to the server when nobody here takes one. Sound is not part of it. */
public final class TryCalls {
    public static void main(String[] args) throws Exception {
        var parts = new LinkedHashMap<String, Pair.Life>();
        parts.put("link", pair -> {
            for (var connector : pair.both) pair.server.link("us", connector);
            pair.server.say("anna", "us", "K1", "text", "{conversation:'so that her number is known'}");
            for (var connector : pair.both) connector.message("K1");
        });
        var anna = "Tag:'call',Attrs:{from:'800000000000002%s@lid',t:'1766500100',platform:'android',version:'2.26.1'%s}";
        var call = "'call-creator':'800000000000002:0@lid','call-id':'%s',caller_pn:'19990000002@s.whatsapp.net'";
        parts.put("rings", pair -> each(pair, "rings", anna, "", "Tag:'offer',Attrs:{" + call.formatted("C1") + "},Content:[{Tag:'audio',Attrs:{enc:'opus',rate:'16000'}}]"));
        parts.put("ends", pair -> each(pair, "ends", anna, "", "Tag:'terminate',Attrs:{" + call.formatted("C1") + ",reason:'timeout'}"));
        parts.put("video", pair -> each(pair, "video", anna, "", "Tag:'offer',Attrs:{" + call.formatted("C2") + "},Content:[{Tag:'video',Attrs:{}}]"));
        parts.put("taken", pair -> each(pair, "taken", anna, "", "Tag:'accept',Attrs:{" + call.formatted("C2") + "}"));
        parts.put("over", pair -> each(pair, "over before we came", anna, "", "Tag:'offer',Attrs:{" + call.formatted("C3") + ",is_call_ended:'1',terminate_reason:'accepted_elsewhere'}"));
        parts.put("missed", pair -> each(pair, "missed before we came", anna, "", "Tag:'offer',Attrs:{" + call.formatted("C4") + ",is_call_ended:'1',terminate_reason:'timeout'}"));
        parts.put("group", pair -> each(pair, "group", anna, "", "Tag:'offer_notice',Attrs:{" + call.formatted("C5") + ",media:'audio',type:'group','group-jid':'" + TryBoth.GROUP + "@g.us'}"));
        parts.put("device", pair -> each(pair, "a device refuses", anna, ":3", "Tag:'reject',Attrs:{" + call.formatted("C6") + ",reason:'busy'}"));
        parts.put("person", pair -> each(pair, "a person refuses", anna, "", "Tag:'reject',Attrs:{" + call.formatted("C6") + "}"));
        parts.put("ours", pair -> each(pair, "our own call from the phone", anna, "", "Tag:'terminate',Attrs:{'call-creator':'800000000000001:0@lid','call-id':'C7'}"));
        parts.put("refuse", pair -> {
            var sent = new ArrayList<JsonObject>();
            for (var connector : pair.both) {
                var from = pair.server.lines.size();
                var answer = connector.ok("call.reject", "{from:'800000000000002@lid',callId:'C1'}").getAsJsonObject();
                answer.addProperty("stanza", calls(pair, from, 1).getFirst());
                sent.add(answer);
            }
            TryBoth.compare("call.reject", sent.get(0), sent.get(1));
        });
        Pair.run(parts, args);
    }

    private static void each(Pair pair, String what, String outside, String device, String inside) throws Exception {
        var from = pair.now();
        var before = pair.server.lines.size();
        for (var connector : pair.both) pair.server.tell("{do:'node',jid:'" + pair.jid(connector) + "',node:{" + outside.formatted(device, ",id:'N" + before + "'") + ",Content:[{" + inside + "}]}}");
        pair.each(from, "call");
        Thread.sleep(400);
        var told = new ArrayList<JsonObject>();
        for (var connector : pair.both) synchronized (connector.all) {
            var list = new JsonArray();
            connector.all.subList(from.get(connector), connector.all.size()).stream().filter(line -> line.has("event") && line.get("event").getAsString().startsWith("call")).forEach(list::add);
            var all = new JsonObject();
            all.add("told", list);
            told.add(all);
        }
        TryBoth.compare(what, told.get(0), told.get(1));
        for (var line : calls(pair, before, 0)) System.out.println("  sent back: " + line);
    }

    /** What the connectors sent to the server about calls. */
    private static List<String> calls(Pair pair, int from, int wanted) throws Exception {
        for (var i = 0; ; i++) {
            List<String> found;
            synchronized (pair.server.lines.all) {
                found = pair.server.lines.all.subList(from, pair.server.lines.all.size()).stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("unknown"))
                        .map(line -> line.get("xml").getAsString().replaceAll(" id=\"[^\"]*\"", "")).toList();
            }
            if (found.size() >= wanted || i > 40) return found;
            Thread.sleep(50);
        }
    }
}
