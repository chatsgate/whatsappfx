package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import com.google.gson.JsonObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;

/**
 * PRP 0011: made-up conversations that use everything the chat area draws (runs from one sender, a reply with its quote, reactions,
 * an edit, a delete, a forward, a photo, calls), as the connector would journal them, into the scratch home of {@link PreviewData}.
 */
public final class PreviewChats {

    public static final String TRIP = "120363000000000002@g.us", MEERA = person("15550100003"), RAVI = person("15550100002");
    static final Map<String, String> NAMES = Map.of(MEERA, "Meera", RAVI, "Ravi");

    private PreviewChats() {}

    public static void add(Hub h) throws Exception {
        var t = LocalDate.now().atTime(9, 0).atZone(ZoneId.systemDefault()).toEpochSecond();
        chat(h, TRIP, "Weekend trip", 0, t + 3600);
        say(h, TRIP, "t1", false, MEERA, t - 86400, "Who is bringing the maps?", null);
        say(h, TRIP, "t2", true, null, t - 86000, "I will. Paper ones too.", null);
        say(h, TRIP, "t3", false, MEERA, t, "Train leaves at 9:40 from platform 3", null);
        say(h, TRIP, "t4", false, MEERA, t + 20, "Meet at the clock tower at 9:15?", null);
        say(h, TRIP, "t5", false, RAVI, t + 60, "Works for me", null);
        say(h, TRIP, "t6", true, null, t + 120, "Yes, see you at the clock tower", quote("t4", MEERA, "Meet at the clock tower at 9:15?"));
        react(h, TRIP, "r1", false, RAVI, t + 130, "t6", "👍");
        react(h, TRIP, "r2", false, MEERA, t + 140, "t6", "❤️");
        react(h, TRIP, "r3", false, MEERA, t + 150, "t3", "👍");
        say(h, TRIP, "t7", false, RAVI, t + 300, "Bring a jacket, it gets cold up there", null);
        op(h, TRIP, "t8", false, RAVI, t + 330, protocol("t7", "MESSAGE_EDIT", "Bring a warm jacket, it gets cold up there"));
        say(h, TRIP, "t9", false, MEERA, t + 400, "wrong chat, sorry", null);
        op(h, TRIP, "t10", false, MEERA, t + 420, protocol("t9", "REVOKE", null));
        photo(h, TRIP, "t11", false, RAVI, t + 500, "The view from the top last year");
        forwarded(h, TRIP, "t12", false, MEERA, t + 600, "Weather: sunny, 18 degrees, light wind");
        say(h, TRIP, "t13", true, null, t + 700, "Perfect. Packing now.", null);
        say(h, TRIP, "t14", true, null, t + 710, "See you all tomorrow morning", null);

        var asha = person("15550100001");
        call(h, asha, "C0FFEE01", "offer", false, t + 1000, "audio", null);
        call(h, asha, "C0FFEE01", "terminate", false, t + 1030, null, "timeout");
        say(h, asha, "a5", false, asha, t + 1100, "Sorry, I missed you. Call now?", null);
        call(h, asha, "C0FFEE02", "accept", true, t + 1200, null, null);
        call(h, asha, "C0FFEE02", "terminate", true, t + 1452, null, null);
        say(h, asha, "a6", false, asha, t + 1500, "Thanks, all clear now", null);
        react(h, asha, "a7", true, null, t + 1510, "a6", "🙏");
    }

    static void say(Hub h, String chat, String id, boolean mine, String from, long ts, String text, JsonObject context) {
        var body = new JsonObject();
        if (context == null) body.addProperty("conversation", text);
        else {
            var ext = new JsonObject();
            ext.addProperty("text", text);
            ext.add("contextInfo", context);
            body.add("extendedTextMessage", ext);
        }
        put(h, chat, id, mine, from, ts, "text", text, body, null);
    }

    static JsonObject quote(String id, String sender, String text) {
        var q = new JsonObject();
        q.addProperty("conversation", text);
        var ctx = new JsonObject();
        ctx.addProperty("stanzaID", id);
        ctx.addProperty("participant", sender);
        ctx.add("quotedMessage", q);
        return ctx;
    }

    static void react(Hub h, String chat, String id, boolean mine, String from, long ts, String target, String emoji) {
        var r = new JsonObject();
        r.add("key", key(chat, target));
        r.addProperty("text", emoji);
        var body = new JsonObject();
        body.add("reactionMessage", r);
        put(h, chat, id, mine, from, ts, "reaction", emoji, body, null);
    }

    static JsonObject protocol(String target, String type, String newText) {
        var p = new JsonObject();
        p.add("key", key("", target));
        p.addProperty("type", type);
        if (newText != null) {
            var e = new JsonObject();
            e.addProperty("conversation", newText);
            p.add("editedMessage", e);
        }
        var body = new JsonObject();
        body.add("protocolMessage", p);
        return body;
    }

    static void op(Hub h, String chat, String id, boolean mine, String from, long ts, JsonObject body) {
        put(h, chat, id, mine, from, ts, "text", "", body, null);
    }

    static void forwarded(Hub h, String chat, String id, boolean mine, String from, long ts, String text) {
        var ctx = new JsonObject();
        ctx.addProperty("isForwarded", true);
        ctx.addProperty("forwardingScore", 1);
        var ext = new JsonObject();
        ext.addProperty("text", text);
        ext.add("contextInfo", ctx);
        var body = new JsonObject();
        body.add("extendedTextMessage", ext);
        put(h, chat, id, mine, from, ts, "text", text, body, null);
    }

    /** A picture message: a made-up landscape as its thumbnail, no file (so it shows the thumbnail as a phone would before download). */
    static void photo(Hub h, String chat, String id, boolean mine, String from, long ts, String caption) throws Exception {
        var img = new BufferedImage(96, 64, BufferedImage.TYPE_INT_RGB);
        for (var y = 0; y < 64; y++)
            for (var x = 0; x < 96; x++) {
                var hill = y > 38 + 10 * Math.sin(x / 14.0) ? 1 : 0;
                img.setRGB(x, y, hill == 1 ? new java.awt.Color(60 + y, 120 + y / 2, 70).getRGB() : new java.awt.Color(120 + y, 170 + y, 230).getRGB());
            }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", bytes);
        var im = new JsonObject();
        im.addProperty("caption", caption);
        im.addProperty("JPEGThumbnail", Base64.getEncoder().encodeToString(bytes.toByteArray()));
        im.addProperty("width", 1200);
        im.addProperty("height", 800);
        var body = new JsonObject();
        body.add("imageMessage", im);
        var media = new JsonObject();
        media.addProperty("kind", "image");
        media.addProperty("mimetype", "image/jpeg");
        media.addProperty("size", 182_000);
        put(h, chat, id, mine, from, ts, "media", caption, body, media);
    }

    static void call(Hub h, String chat, String callId, String state, boolean mine, long ts, String media, String detail) {
        var text = (media == null ? "" : media + " ") + "call " + state + (detail == null ? "" : " (" + detail + ")");
        put(h, chat, "call-" + callId + "-" + state, mine, chat, ts, "call", text, null, null);
    }

    static void put(Hub h, String chat, String id, boolean mine, String from, long ts, String type, String text, JsonObject body, JsonObject media) {
        var m = new JsonObject();
        m.addProperty("source", "live");
        m.addProperty("chat", chat);
        m.addProperty("id", id);
        m.addProperty("fromMe", mine);
        m.addProperty("isGroup", chat.endsWith("@g.us"));
        m.addProperty("ts", ts);
        m.addProperty("type", type);
        m.addProperty("text", text);
        if (!mine && from != null) { m.addProperty("sender", from); m.addProperty("pushName", NAMES.getOrDefault(from, "Asha")); }
        if (body != null) m.add("body", body);
        if (media != null) m.add("media", media);
        h.ingest.message(m);
    }

    static JsonObject key(String chat, String target) {
        var k = new JsonObject();
        k.addProperty("remoteJID", chat);
        k.addProperty("ID", target);
        return k;
    }
}
