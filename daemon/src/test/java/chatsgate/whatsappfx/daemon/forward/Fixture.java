package chatsgate.whatsappfx.daemon.forward;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import module java.base;

import static datapotter.arcadedbhelper.Upsert.upsert;

/**
 * Made-up messages (Asha, Ravi, fictional 555-01xx numbers) as the connector would emit them, through the real ingest into the test
 * home's index and journal, under an account of their own; and a fake connector that records what it was asked and answers as told.
 */
final class Fixture implements Ports {

    static final String ASHA = "15550100001@s.whatsapp.net", RAVI = "15550100002@s.whatsapp.net", ME = "15550100009@s.whatsapp.net",
            GROUP = "120363000000000077@g.us";
    static final long NOW = 1_765_000_000L;

    final String account = "fw" + System.nanoTime();
    final Journal journal = new Journal(account);
    final Database db = IndexDb.open().db();
    final Ingest ingest = new Ingest(account, journal, db);
    final List<Map<String, Object>> calls = new ArrayList<>();
    final List<String> fetched = new ArrayList<>();
    /** Ids whose forward the fake connector refuses, with its error. */
    final Map<String, String> refuse = new HashMap<>();
    /** What a download gives: a path, or an exception's message when it starts with "!". */
    String fetchAnswer = "!expired: media no longer on WhatsApp servers";

    void message(String chat, String id, boolean mine, String sender, long ts, String text, String body) {
        var m = new JsonObject();
        m.addProperty("source", "live");
        m.addProperty("chat", chat);
        m.addProperty("sender", mine ? ME : sender);
        m.addProperty("fromMe", mine);
        m.addProperty("isGroup", chat.endsWith("@g.us"));
        m.addProperty("id", id);
        m.addProperty("ts", ts);
        m.addProperty("type", "text");
        m.addProperty("text", text);
        var b = JsonParser.parseString(body).getAsJsonObject();
        m.add("body", b);
        var kind = chatsgate.whatsappfx.daemon.timeline.Bodies.kind(b);
        if (kind != null && Content.MEDIA.contains(kind + "Message")) {
            var media = new JsonObject();
            media.addProperty("kind", kind);
            media.addProperty("size", 2048);
            media.addProperty("expired", false);
            m.add("media", media);
        }
        ingest.message(m);
    }

    void text(String chat, String id, boolean mine, String sender, long ts, String text) {
        var b = new JsonObject();
        b.addProperty("conversation", text);
        message(chat, id, mine, sender, ts, text, b.toString());
    }

    /** An image with its keys, as the connector journals one. */
    void image(String chat, String id, boolean mine, String sender, long ts, String caption) {
        message(chat, id, mine, sender, ts, caption, "{\"imageMessage\":{\"caption\":\"" + caption + "\",\"mimetype\":\"image/jpeg\",\"mediaKey\":\"AQID\","
                + "\"directPath\":\"/v/t62/x\",\"fileEncSHA256\":\"BAUG\",\"fileSHA256\":\"BwgJ\",\"fileLength\":\"2048\"}}");
    }

    void state(String chat, String id, String state, String local) {
        db.transaction(() -> upsert(db, WaMessage.TYPEDEF).key(WaMessage.$key, WaMessage.keyOf(account, chat, id))
                .set(WaMessage.$mediaState, state).set(WaMessage.$localPath, local).save());
    }

    void protocol(String chat, String id, boolean mine, long ts, String target, String type, String editText) {
        var k = new JsonObject();
        k.addProperty("remoteJID", chat);
        k.addProperty("fromMe", mine);
        k.addProperty("ID", target);
        var p = new JsonObject();
        p.add("key", k);
        p.addProperty("type", type);
        if (editText != null) {
            var e = new JsonObject();
            e.addProperty("conversation", editText);
            p.add("editedMessage", e);
            p.addProperty("timestampMS", String.valueOf(ts * 1000));
        }
        var b = new JsonObject();
        b.add("protocolMessage", p);
        message(chat, id, mine, mine ? null : chat, ts, "", b.toString());
    }

    List<Item> read(String chat, String... ids) {
        return Items.read(db, journal, account, chat, List.of(ids), NOW + 100);
    }

    @Override
    public JsonObject call(String cmd, Map<String, Object> args, long timeoutSeconds) {
        calls.add(new LinkedHashMap<>(args));
        var r = new JsonObject();
        var body = String.valueOf(args.get("body"));
        var no = refuse.entrySet().stream().filter(e -> body.contains(e.getKey())).findFirst();
        r.addProperty("ok", no.isEmpty());
        if (no.isPresent()) r.addProperty("error", no.get().getValue());
        else { var res = new JsonObject(); res.addProperty("id", "NEW" + calls.size()); r.add("result", res); }
        return r;
    }

    @Override
    public Path fetch(String chat, String id) {
        fetched.add(id);
        if (fetchAnswer.startsWith("!")) throw new IllegalStateException(fetchAnswer.substring(1));
        return Path.of(fetchAnswer);
    }
}
