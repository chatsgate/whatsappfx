package chatsgate.whatsappfx.daemon.forward;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Hub;
import com.google.gson.JsonParser;

import module java.base;

/**
 * Forwarding messages, as WhatsApp does it: to at most five chats at a time, and a message "forwarded many times" to one chat at
 * a time; the messages go in the order they were written, each marked as forwarded by the connector. One message that fails does
 * not stop the rest, and nothing is tried twice: a person sees what failed and why, and decides. The chats window and
 * {@code whatsappcli forward} both send through here.
 */
public final class Forwards {

    public static final int MAX_CHATS = 5, MANY_TIMES = 5;
    /** How long WhatsApp surely keeps an attachment on its servers; it drops them after about two weeks (PRP 0001). */
    public static final long FRESH_S = 7 * 86400;
    public static final String EXPIRED = "WhatsApp no longer has this file, and no copy of it was saved on this PC";

    private Forwards() {}

    public static List<Item> read(Hub hub, String chat, Collection<String> ids) {
        return Items.read(hub.index.db(), hub.journal, hub.account, chat, ids, System.currentTimeMillis() / 1000);
    }

    /** How many chats these may go to at once: five, or one when any of them was already forwarded many times. */
    public static int maxChats(Collection<Item> items) {
        return items.stream().anyMatch(i -> i.score() >= MANY_TIMES) ? 1 : MAX_CHATS;
    }

    /** Every item to one chat, in order; {@code each} hears every outcome as it lands (from this thread). */
    public static List<Outcome> to(String target, List<Item> items, Ports ports, Consumer<Outcome> each) {
        var out = new ArrayList<Outcome>();
        for (var it : items) {
            var o = one(it, target, ports, System.currentTimeMillis() / 1000);
            out.add(o);
            if (each != null) each.accept(o);
        }
        return out;
    }

    public static Outcome one(Item it, String target, Ports ports, long now) {
        var route = Route.of(it, now);
        var o = new Outcome().id(it.id()).to(target).route(route.words);
        try {
            var args = new LinkedHashMap<String, Object>();
            args.put("chat", target);
            args.put("body", it.body() == null ? null : JsonParser.parseString(it.body()));
            args.put("fromMe", it.fromMe());
            switch (route) {
                case NONE -> throw new IllegalStateException(Route.why(it));
                case BODY -> { }
                case KEYS -> { if (it.local() != null) args.put("local", it.local()); }
                case UPLOAD -> args.put("path", it.local());
                case FETCH -> args.put("local", ports.fetch(it.chat(), it.id()).toString());
            }
            var reply = ports.call("forward", args, route == Route.UPLOAD ? Math.min(1500, 120 + it.size() / (200 * 1024)) : 120);
            if (reply == null || !reply.has("ok") || !reply.get("ok").getAsBoolean())
                throw new IllegalStateException(reply != null && reply.has("error") ? reply.get("error").getAsString() : "no answer from the connector");
            var result = reply.has("result") && reply.get("result").isJsonObject() ? reply.getAsJsonObject("result") : null;
            o.ok(true).newId(result != null && result.has("id") ? result.get("id").getAsString() : null);
        } catch (Exception e) {
            var why = e.getMessage() == null ? e.toString() : e.getMessage();
            if (why.startsWith("expired")) why = EXPIRED;
            Log.warn("forward of " + it.id() + " to " + target + " failed: " + why);
            o.ok(false).error(why);
        }
        return o;
    }

    /** {@code whatsappcli forward}: the picked messages of {@code chat} to {@code target}, and what became of each. */
    public static Map<String, Object> verb(Hub hub, String chat, List<String> ids, String target, Ports ports) {
        var items = read(hub, chat, ids);
        var outcomes = to(target, items, ports, null);
        var m = new LinkedHashMap<String, Object>();
        m.put("to", target);
        m.put("forwarded", outcomes.stream().filter(Outcome::ok).count());
        m.put("failed", outcomes.stream().filter(o -> !o.ok()).count());
        m.put("maxChats", maxChats(items));
        m.put("results", outcomes.stream().map(Forwards::row).toList());
        return m;
    }

    static Map<String, Object> row(Outcome o) {
        var m = new LinkedHashMap<String, Object>();
        m.put("id", o.id());
        m.put("ok", o.ok());
        m.put("how", o.route());
        if (o.newId() != null) m.put("newId", o.newId());
        if (o.error() != null) m.put("error", o.error());
        return m;
    }
}
