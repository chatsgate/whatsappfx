package chatsgate.whatsappfx.daemon.timeline;

import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.obj;
import static chatsgate.whatsappfx.core.Json.str;

/**
 * Reading a message body as the connector journals it (protojson, proto field names): its text, what kind it is, the message it
 * quotes, whether it was forwarded. The connector's own textOf, in Java, so a body read back later says the same thing.
 */
public final class Bodies {

    static final List<String> KINDS = List.of("image", "video", "audio", "document", "sticker", "contact", "location", "poll");

    private Bodies() {}

    /** The words of a message: its text, or a caption, or a document's title; null when it has none. */
    public static String text(JsonObject m) {
        if (m == null) return null;
        m = unwrap(m);
        var t = str(m, "conversation");
        if (t != null) return t;
        t = str(obj(m, "extendedTextMessage"), "text");
        if (t != null) return t;
        for (var k : List.of("imageMessage", "videoMessage", "documentMessage")) {
            var inner = obj(m, k);
            if (inner == null) continue;
            var caption = str(inner, "caption");
            return caption != null && !caption.isBlank() ? caption : str(inner, "title");
        }
        var poll = obj(m, "pollCreationMessage");
        if (poll == null) poll = obj(m, "pollCreationMessageV3");
        return poll != null ? str(poll, "name") : null;
    }

    /** "image", "video", "audio", "document", "sticker", "contact", "location", "poll", or null for text. */
    public static String kind(JsonObject m) {
        if (m == null) return null;
        m = unwrap(m);
        for (var k : KINDS) if (m.has(k + "Message")) return k;
        if (m.has("contactsArrayMessage")) return "contact";
        if (m.has("liveLocationMessage")) return "location";
        if (m.has("pollCreationMessageV3")) return "poll";
        return null;
    }

    /** The reply's quote of an earlier message, or null when this message quotes nothing. */
    public static Quote quote(JsonObject body) {
        var ctx = context(body);
        var id = str(ctx, "stanzaID");
        if (id == null) return null;
        var quoted = obj(ctx, "quotedMessage");
        return new Quote().id(id).sender(str(ctx, "participant")).text(text(quoted)).kind(kind(quoted));
    }

    /** Forwarded (once, or "many times" from a score of 5). 0: not forwarded. */
    public static int forwarded(JsonObject body) {
        var ctx = context(body);
        if (ctx == null || !ctx.has("isForwarded") || !ctx.get("isForwarded").getAsBoolean()) return 0;
        return ctx.has("forwardingScore") ? Math.max(1, ctx.get("forwardingScore").getAsInt()) : 1;
    }

    /** The contextInfo of whichever kind of message this is. */
    static JsonObject context(JsonObject body) {
        if (body == null) return null;
        var m = unwrap(body);
        for (var e : m.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            var ctx = obj(e.getValue().getAsJsonObject(), "contextInfo");
            if (ctx != null) return ctx;
        }
        return null;
    }

    /** A document with a caption, a view-once and an ephemeral message carry the real one inside. */
    static JsonObject unwrap(JsonObject m) {
        for (var w : List.of("documentWithCaptionMessage", "viewOnceMessage", "viewOnceMessageV2", "ephemeralMessage")) {
            var inner = obj(obj(m, w), "message");
            if (inner != null) return unwrap(inner);
        }
        return m;
    }
}
