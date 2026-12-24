package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.util.*;

/** Lost connections, refused logins and strange endings: the number stays linked, comes back by itself, and does not call without a pause. */
public final class TryDrops {
    public static void main(String[] args) throws Exception {
        var parts = new LinkedHashMap<String, Pair.Life>();
        parts.put("linked", pair -> { for (var each : pair.both) pair.server.link("us", each); });
        parts.put("dropped", pair -> {
            var from = pair.now();
            for (var each : pair.both) pair.server.tell("{do:drop,jid:'" + pair.jid(each) + "'}");
            pair.each(from, "disconnected");
            pair.each(from, "connected");
            pair.compare("dropped", from);
        });
        parts.put("nobody answers for a while", pair -> {
            var from = pair.now();
            pair.server.tell("{do:down,on:true}");
            pair.each(from, "disconnected");
            pair.server.say("anna", "us", "D1", "text", "{conversation:'meanwhile'}");
            Thread.sleep(2500);
            pair.server.tell("{do:down,on:false}");
            pair.each(from, "connected");
            for (var each : pair.both) each.message("D1");
            pair.compare("down for a while", from);
        });
        parts.put("strange endings", pair -> { // Cobalt's original gave up the link here
            for (var ending : List.of("{Tag:'stream:error',Attrs:{code:'401'},Content:[{Tag:'conflict',Attrs:{type:'something new'}}]}", "{Tag:'stream:error',Attrs:{code:'516'}}")) {
                var from = pair.java.size();
                pair.server.tell("{do:node,jid:'" + pair.jid(pair.java) + "',node:" + ending + "}");
                pair.java.event(from, "connected");
                System.out.println("java after " + ending + ": " + pair.java.ok("status", "{}"));
            }
        });
        parts.put("refused again and again", pair -> {
            var before = pair.server.lines.size();
            var from = pair.java.size();
            pair.server.tell("{do:fail,time:3,attrs:{reason:'503'}}");
            pair.server.tell("{do:drop,jid:'" + pair.jid(pair.java) + "'}");
            var times = new ArrayList<Long>();
            for (var i = 0; i < 3; i++) {
                var at = i;
                pair.server.lines.await(before, "refusal " + i, line -> refusals(pair.server.lines, before) > at);
                times.add(System.nanoTime() / 1_000_000);
            }
            pair.java.event(from, "connected");
            System.out.println("java called again after " + (times.get(1) - times.get(0)) + " and " + (times.get(2) - times.get(1)) + " ms");
            if (times.get(1) - times.get(0) < 400 || times.get(2) - times.get(1) < 900) throw new AssertionError("it calls without a pause");
        });
        parts.put("banned for a while", pair -> {
            var from = pair.now();
            for (var each : pair.both) {
                pair.server.tell("{do:fail,attrs:{reason:'402',code:'101',expire:'3600'}}");
                pair.server.tell("{do:drop,jid:'" + pair.jid(each) + "'}");
                each.event(from.get(each), "banned");
            }
            pair.compare("banned", from);
            var again = pair.now();
            for (var each : pair.both) each.ok("connect", "{}");
            pair.each(again, "connected");
            pair.compare("connected after a ban", again);
        });
        parts.put("out of date", pair -> { // before a disconnect was asked for: after one, the Go connector would stay offline (002M)
            var from = pair.now();
            pair.server.tell("{do:version,number:'1099999990',time:1099999999}");
            for (var each : pair.both) pair.server.tell("{do:drop,jid:'" + pair.jid(each) + "'}");
            pair.each(from, "connected");
            pair.compare("refused, a newer number taken", from);
            var again = pair.now();
            pair.server.tell("{do:version,number:'1100000001',time:1099999999}");
            for (var each : pair.both) pair.server.tell("{do:drop,jid:'" + pair.jid(each) + "'}");
            pair.each(again, "outdated");
            pair.compare("refused, no newer number", again);
            pair.server.tell("{do:version,number:'0',time:0}");
            for (var each : pair.both) each.ok("connect", "{}");
        });
        parts.put("asked to disconnect", pair -> {
            var from = pair.now();
            for (var each : pair.both) each.ok("disconnect", "{}");
            Thread.sleep(500);
            pair.compare("disconnect", from);
            for (var each : pair.both) each.ok("connect", "{}");
            pair.each(from, "connected");
            pair.compare("connect", from);
        });
        Pair.run(parts, args);
    }

    private static long refusals(Lines server, int from) {
        synchronized (server.all) {
            return server.all.subList(from, server.all.size()).stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("refusing")).count();
        }
    }
}
