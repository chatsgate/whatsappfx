package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.core.model.WaMessage;
import chatsgate.whatsappfx.daemon.timeline.Timeline;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import module java.base;

import static datapotter.arcadedbhelper.Upsert.upsert;

/** One person with two addresses (Asha), others with one, made up and sent through the real ingest under an account of their own. */
final class Scratch {

    static final String PN = "15550100001@s.whatsapp.net", LID = "900000000001@lid", RAVI = "15550100002@s.whatsapp.net", RAVI_LID = "900000000002@lid",
            GROUP = "120363000000000077@g.us";
    static final long T = 1_765_000_000L;

    final String account;
    final Journal journal;
    final Database db = IndexDb.open().db();
    final Ingest ingest;

    Scratch() { this("op" + System.nanoTime()); }

    Scratch(String account) {
        this.account = account;
        journal = new Journal(account);
        ingest = new Ingest(account, journal, db);
    }

    /** {@code pn}: the number the connector named for the chat, or null when it knew none. */
    void text(String chat, String pn, String id, boolean mine, long ts, String text) {
        message(chat, pn, id, mine, ts, "text", text, "{\"conversation\":\"" + text + "\"}");
    }

    void message(String chat, String pn, String id, boolean mine, long ts, String type, String text, String body) {
        var m = new JsonObject();
        m.addProperty("source", "live");
        m.addProperty("chat", chat);
        if (pn != null) m.addProperty("chatPn", pn);
        m.addProperty("sender", mine ? "15550100009@s.whatsapp.net" : chat);
        m.addProperty("fromMe", mine);
        m.addProperty("isGroup", chat.endsWith("@g.us"));
        m.addProperty("id", id);
        m.addProperty("ts", ts);
        m.addProperty("type", type);
        m.addProperty("text", text);
        m.add("body", JsonParser.parseString(body));
        if (body.contains("imageMessage")) m.add("media", JsonParser.parseString("{\"kind\":\"image\",\"size\":10}"));
        ingest.message(m);
    }

    void react(String chat, String pn, String id, long ts, String target, String emoji) {
        message(chat, pn, id, false, ts, "reaction", emoji, "{\"reactionMessage\":{\"key\":{\"ID\":\"" + target + "\"},\"text\":\"" + emoji + "\",\"senderTimestampMS\":\"" + ts * 1000 + "\"}}");
    }

    void chat(String json) { ingest.chat(json(json)); }

    void contact(String jid, String full, String push) {
        var c = new JsonObject();
        c.addProperty("jid", jid);
        c.addProperty("fullName", full);
        c.addProperty("pushName", push);
        ingest.contact(c);
    }

    void filed(String chat, String id, String path) {
        db.transaction(() -> upsert(db, WaMessage.TYPEDEF).key(WaMessage.$key, WaMessage.keyOf(account, chat, id)).set(WaMessage.$mediaState, "done").set(WaMessage.$localPath, path).save());
    }

    List<Map<String, Object>> chats() { return Queries.chats(db, account, null, 100); }

    Map<String, Object> only() {
        var all = chats();
        if (all.size() != 1) throw new AssertionError("one chat expected: " + all);
        return all.getFirst();
    }

    List<Map<String, Object>> shown(String chat) {
        return Timeline.view(db, journal, account, chat, Queries.messages(db, account, chat, null, null, 500), T + 100_000);
    }

    static JsonObject json(String s) { return JsonParser.parseString(s.replace('\'', '"')).getAsJsonObject(); }

    static List<Object> ids(List<Map<String, Object>> rows) { return rows.stream().map(r -> r.get("id")).toList(); }
}
