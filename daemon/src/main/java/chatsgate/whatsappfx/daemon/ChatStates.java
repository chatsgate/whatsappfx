package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static datapotter.arcadedbhelper.Query.query;
import static datapotter.arcadedbhelper.Upsert.upsert;

/**
 * What a chat is as a whole (pinned, archived, unread), in the index. Changes come from the phone ({@code chatstate} events) and from this
 * app, which tells WhatsApp first and writes here once it has said yes.
 */
public final class ChatStates {

    /** WhatsApp's own limit; the phone drops a pin beyond it. */
    static final int MAX_PINS = 3;

    private ChatStates() {}

    /** A {@code chatstate} event; returns the chats it changed. */
    static List<String> apply(Database db, String account, JsonObject d) {
        var changed = new ArrayList<String>();
        for (var jid : targets(db, account, Json.str(d, "jid"), Json.str(d, "alt"))) {
            var pinned = Json.num(d, "pinned");
            var read = Json.bool(d, "read");
            if (pinned != null) save(db, account, jid, u -> u.set(WaChat.$pinned, pinned));
            var archived = Json.bool(d, "archived");
            if (archived != null) save(db, account, jid, u -> u.set(WaChat.$archived, archived));
            if (Boolean.FALSE.equals(read)) save(db, account, jid, u -> u.set(WaChat.$markedUnread, true));
            if (Boolean.TRUE.equals(read)) {
                var ts = Json.num(d, "ts");
                if (ts == null || !incomingAfter(db, account, jid, ts)) readOne(db, account, jid);
            }
            changed.add(jid);
        }
        return changed;
    }

    /** The jid and its other name (number or LID), whichever the index knows; the jid itself when it knows neither and the state is news. */
    static List<String> targets(Database db, String account, String jid, String alt) {
        var out = new ArrayList<String>();
        for (var j : new String[]{jid, alt}) {
            if (j != null && (find(db, account, j) != null || query(db, WaMessage.TYPEDEF)
                    .eq(WaMessage.$account, account).eq(WaMessage.$chat, j).firstOrNull() != null)) out.add(j);
        }
        // the connector may know no other name for it, and the index does
        for (var j : new String[]{jid, alt}) if (j != null) for (var k : Pairs.chat(db, account, j)) if (!k.equals(j) && !out.contains(k)) out.add(k);
        if (out.isEmpty() && jid != null) out.add(jid);
        return out;
    }

    private static boolean incomingAfter(Database db, String account, String jid, long ts) {
        var found = Sql.all(db, "select ts from WaMessage where chat = '" + Sql.esc(jid) + "' and ts > " + ts
                + " and account = '" + Sql.esc(account) + "' and fromMe = false");
        return !found.isEmpty();
    }

    /** Nothing in this chat is unread any more, under either address of its person. */
    public static void read(Database db, String account, String jid) {
        for (var j : Pairs.chat(db, account, jid)) readOne(db, account, j);
    }

    private static void readOne(Database db, String account, String jid) {
        var c = find(db, account, jid);
        if (c == null || (c.unreadCount() == null || c.unreadCount() == 0) && !Boolean.TRUE.equals(c.markedUnread())) return;
        save(db, account, jid, u -> u.set(WaChat.$unreadCount, 0L).set(WaChat.$markedUnread, false));
    }

    /** Looked at here: the count goes, a "marked as unread" stays. */
    public static void seen(Database db, String account, String jid) {
        for (var j : Pairs.chat(db, account, jid)) {
            var c = find(db, account, j);
            if (c != null && c.unreadCount() != null && c.unreadCount() > 0) save(db, account, j, u -> u.set(WaChat.$unreadCount, 0L));
        }
    }

    /** One more message waiting here. */
    public static void arrived(Database db, String account, String jid) {
        var c = find(db, account, jid);
        var n = c == null || c.unreadCount() == null ? 0 : c.unreadCount();
        save(db, account, jid, u -> u.set(WaChat.$unreadCount, n + 1));
    }

    public static void pin(Hub hub, String jid, boolean on) throws Exception {
        if (on && pins(hub.index.db(), hub.account) >= MAX_PINS)
            throw new IllegalStateException("WhatsApp allows " + MAX_PINS + " pinned chats: unpin one first");
        call(hub, "chat.pin", Map.of("chat", jid, "pinned", on));
        var at = on ? System.currentTimeMillis() / 1000 : 0L;
        for (var j : Pairs.chat(hub.index.db(), hub.account, jid)) save(hub.index.db(), hub.account, j, u -> u.set(WaChat.$pinned, at));
    }

    static long pins(Database db, String account) {
        return Sql.all(db, "select from WaChat where account = '" + Sql.esc(account) + "' and pinned > 0").stream()
                .map(c -> Pairs.chat(db, account, String.valueOf(c.get("jid"))).getFirst()).distinct().count();
    }

    /** Marks the chat read or unread on the phone too; no read receipt goes to the other side. */
    public static void mark(Hub hub, String jid, boolean asRead) throws Exception {
        var args = new LinkedHashMap<String, Object>();
        args.put("chat", jid);
        args.put("read", asRead);
        var rows = Queries.messages(hub.index.db(), hub.account, jid, null, null, 1);
        if (!rows.isEmpty() && rows.getFirst().get("id") != null) {
            var m = rows.getFirst();
            args.put("chat", m.get("chat")); // named by its newest message, so by the address that one has
            args.put("id", m.get("id"));
            args.put("ts", m.get("ts"));
            args.put("fromMe", Boolean.TRUE.equals(m.get("fromMe")));
            if (m.get("sender") != null) args.put("sender", m.get("sender"));
        }
        call(hub, "chat.mark", args);
        if (asRead) read(hub.index.db(), hub.account, jid);
        else for (var j : Pairs.chat(hub.index.db(), hub.account, jid)) save(hub.index.db(), hub.account, j, u -> u.set(WaChat.$markedUnread, true));
    }

    private static void call(Hub hub, String cmd, Map<String, Object> args) throws Exception {
        hub.requireLinked();
        var reply = hub.connector.call(cmd, args, 120);
        if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
    }

    static WaChat find(Database db, String account, String jid) {
        return query(db, WaChat.TYPEDEF).eq(WaChat.$key, WaChat.keyOf(account, jid)).firstOrNull();
    }

    static synchronized void save(Database db, String account, String jid, Consumer<datapotter.arcadedbhelper.Upsert<WaChat>> body) {
        db.transaction(() -> {
            var u = upsert(db, WaChat.TYPEDEF).key(WaChat.$key, WaChat.keyOf(account, jid))
                    .set(WaChat.$account, account).set(WaChat.$jid, jid).set(WaChat.$isGroup, jid.endsWith("@g.us"));
            body.accept(u);
            u.save();
        });
    }
}
