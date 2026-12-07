package chatsgate.whatsappfx.daemon.timeline;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.daemon.Queries;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;

import module java.base;

/**
 * Made-up messages as the connector would emit them (Asha, Ravi, fictional 555-01xx numbers), through the real ingest into the
 * test home's index and journal, under an account of their own so runs never meet.
 */
final class Synthetic {

    static final String ASHA = "15550100001@s.whatsapp.net", RAVI = "15550100002@s.whatsapp.net", ME = "15550100009@s.whatsapp.net",
            GROUP = "120363000000000077@g.us";

    final String account = "tl" + System.nanoTime();
    final Journal journal = new Journal(account);
    final Database db = IndexDb.open().db();
    final Ingest ingest = new Ingest(account, journal, db);

    JsonObject text(String chat, String id, boolean mine, String sender, long ts, String text) {
        var m = base(chat, id, mine, sender, ts, "text", text);
        var body = new JsonObject();
        body.addProperty("conversation", text);
        m.add("body", body);
        ingest.message(m);
        return m;
    }

    void reaction(String chat, String id, boolean mine, String sender, long ts, String target, String emoji) {
        var r = new JsonObject();
        r.add("key", key(chat, target));
        r.addProperty("text", emoji);
        r.addProperty("senderTimestampMS", String.valueOf(ts * 1000));
        var body = new JsonObject();
        body.add("reactionMessage", r);
        var m = base(chat, id, mine, sender, ts, "reaction", emoji);
        m.add("body", body);
        ingest.message(m);
    }

    /** An edit as the phone sends it (protocolMessage, MESSAGE_EDIT); {@code wrapped}: inside editedMessage, as BuildEdit makes it. */
    void edit(String chat, String id, boolean mine, String sender, long ts, String target, String text, boolean wrapped) {
        var edited = new JsonObject();
        edited.addProperty("conversation", text);
        var p = new JsonObject();
        p.add("key", key(chat, target));
        p.addProperty("type", "MESSAGE_EDIT");
        p.add("editedMessage", edited);
        p.addProperty("timestampMS", String.valueOf(ts * 1000));
        var body = new JsonObject();
        body.add("protocolMessage", p);
        if (wrapped) {
            var inner = body;
            var fp = new JsonObject();
            fp.add("message", inner);
            body = new JsonObject();
            body.add("editedMessage", fp);
        }
        var m = base(chat, id, mine, sender, ts, "text", "");
        m.add("body", body);
        ingest.message(m);
    }

    void revoke(String chat, String id, boolean mine, String sender, long ts, String target) {
        var p = new JsonObject();
        p.add("key", key(chat, target));
        p.addProperty("type", "REVOKE");
        var body = new JsonObject();
        body.add("protocolMessage", p);
        var m = base(chat, id, mine, sender, ts, "text", "");
        m.add("body", body);
        ingest.message(m);
    }

    /** A call state row as connector/calls.go emits it. */
    void call(String chat, String callId, String state, boolean mine, long ts, String media, String detail) {
        var text = (media == null ? "" : media + " ") + "call " + state + (detail == null ? "" : " (" + detail + ")");
        var m = base(chat, "call-" + callId + "-" + state, mine, chat, ts, "call", text);
        var c = new JsonObject();
        c.addProperty("callId", callId);
        c.addProperty("state", state);
        m.add("call", c);
        ingest.message(m);
    }

    List<Map<String, Object>> rows(String chat) {
        return Queries.messages(db, account, chat, null, null, 500);
    }

    List<Map<String, Object>> view(String chat, long now) {
        return Timeline.view(db, journal, account, chat, rows(chat), now);
    }

    static Map<String, Object> byId(List<Map<String, Object>> rows, String id) {
        return rows.stream().filter(r -> id.equals(r.get("id"))).findFirst().orElse(null);
    }

    static JsonObject key(String chat, String target) {
        var k = new JsonObject();
        k.addProperty("remoteJID", chat);
        k.addProperty("fromMe", false);
        k.addProperty("ID", target);
        return k;
    }

    static JsonObject base(String chat, String id, boolean mine, String sender, long ts, String type, String text) {
        var m = new JsonObject();
        m.addProperty("source", "live");
        m.addProperty("chat", chat);
        m.addProperty("sender", mine ? ME : sender);
        m.addProperty("fromMe", mine);
        m.addProperty("isGroup", chat.endsWith("@g.us"));
        m.addProperty("id", id);
        m.addProperty("ts", ts);
        m.addProperty("type", type);
        m.addProperty("text", text);
        return m;
    }
}
