package chatsgate.whatsappfx.daemon.forward;

import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.obj;
import static chatsgate.whatsappfx.core.Json.str;

/**
 * The parts of a journalled body (protojson, proto names) that a forward needs: the content inside its wrappers, whether WhatsApp
 * forwards that kind, the keys of its attachment, and the body with an edit's words in place of the original's.
 */
final class Content {

    static final List<String> MEDIA = List.of("imageMessage", "videoMessage", "audioMessage", "documentMessage", "stickerMessage");
    static final List<String> CAPTIONED = List.of("imageMessage", "videoMessage", "documentMessage");

    private Content() {}

    /** An ephemeral message and a document with a caption carry the real content inside. A view-once one is NOT unwrapped. */
    static JsonObject inner(JsonObject body) {
        var m = body;
        for (var i = 0; i < 3 && m != null; i++) {
            var next = obj(obj(m, "ephemeralMessage"), "message");
            if (next == null) next = obj(obj(m, "documentWithCaptionMessage"), "message");
            if (next == null) return m;
            m = next;
        }
        return m;
    }

    /** Why WhatsApp would not forward this, or null when it would. */
    static String refusal(JsonObject body) {
        var m = inner(body);
        if (m == null) return "the message is not in the journal";
        for (var k : List.of("viewOnceMessage", "viewOnceMessageV2", "viewOnceMessageV2Extension"))
            if (m.has(k)) return "a view-once message cannot be forwarded";
        for (var k : MEDIA)
            if (obj(m, k) != null && obj(m, k).has("viewOnce") && obj(m, k).get("viewOnce").getAsBoolean()) return "a view-once message cannot be forwarded";
        if (m.has("liveLocationMessage")) return "a live location cannot be forwarded";
        if (m.has("pollCreationMessage") || m.has("pollCreationMessageV3")) return "a poll cannot be forwarded from here";
        if (kind(m) == null) return "this kind of message cannot be forwarded";
        return null;
    }

    /** text, image, video, audio, document, sticker, contact, location, or null for anything else. */
    static String kind(JsonObject m) {
        if (m.has("conversation") || m.has("extendedTextMessage")) return "text";
        for (var k : MEDIA) if (m.has(k)) return k.substring(0, k.length() - "Message".length());
        if (m.has("contactMessage") || m.has("contactsArrayMessage")) return "contact";
        if (m.has("locationMessage")) return "location";
        return null;
    }

    /** The attachment's own object (imageMessage ...), or null. */
    static JsonObject attachment(JsonObject body) {
        var m = inner(body);
        for (var k : MEDIA) if (obj(m, k) != null) return obj(m, k);
        return null;
    }

    /** The keys a forward without upload needs: where the file is on WhatsApp's servers and how it is encrypted. */
    static boolean keys(JsonObject body) {
        var a = attachment(body);
        return a != null && present(a, "mediaKey") && present(a, "directPath") && present(a, "fileEncSHA256");
    }

    static boolean present(JsonObject o, String k) {
        var v = str(o, k);
        return v != null && !v.isBlank();
    }

    /** A copy of the body whose words (text or caption) are {@code text}: an edit, which the original body does not hold. */
    static JsonObject withText(JsonObject body, String text) {
        var copy = body.deepCopy();
        var m = inner(copy);
        if (m.has("conversation")) m.addProperty("conversation", text);
        else if (obj(m, "extendedTextMessage") != null) obj(m, "extendedTextMessage").addProperty("text", text);
        else for (var k : CAPTIONED) if (obj(m, k) != null) { obj(m, k).addProperty("caption", text); break; }
        return copy;
    }

    /** A body for words alone, when the journal line is gone but the index still has the text. */
    static JsonObject text(String text) {
        var b = new JsonObject();
        b.addProperty("conversation", text);
        return b;
    }
}
