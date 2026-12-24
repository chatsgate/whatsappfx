package chatsgate.whatsappfx.cobalt;

import com.google.gson.JsonObject;

import java.time.Instant;
import java.util.*;

import static chatsgate.whatsappfx.cobalt.Messages.*;

/** A message sent on to another chat as WhatsApp does it: the content alone, marked as forwarded (forward.go). */
final class Forward {
    private static final String[][] KINDS = {{"extendedTextMessage", "text"}, {"imageMessage", "image"}, {"videoMessage", "video"}, {"audioMessage", "audio"}, {"documentMessage", "document"},
            {"stickerMessage", "sticker"}, {"contactMessage", "contact"}, {"contactsArrayMessage", "contact"}, {"locationMessage", "location"}};
    /** What belongs to the original's encrypted file and would not fit a file uploaded anew. */
    private static final List<String> OF_THE_FILE = List.of("firstScanSidecar", "firstScanLength", "scansSidecar", "scanLengths", "midQualityFileSHA256", "midQualityFileEncSHA256", "staticURL",
            "thumbnailDirectPath", "thumbnailSHA256", "thumbnailEncSHA256", "streamingSidecar", "firstFrameSidecar");

    final JsonObject message;
    final String kind;

    Forward(JsonObject original, boolean fromMe) {
        var from = original;
        if (child(child(from, "ephemeralMessage"), "message") != null) from = child(child(from, "ephemeralMessage"), "message");
        for (var once : List.of("viewOnceMessage", "viewOnceMessageV2", "viewOnceMessageV2Extension")) if (child(from, once) != null) throw once();
        for (var part : List.of("imageMessage", "videoMessage", "audioMessage")) if (yes(child(from, part), "viewOnce")) throw once();
        from = from.deepCopy();
        if (from.has("conversation")) from.add("extendedTextMessage", Out.of("text", text(from, "conversation")));
        var inner = child(child(from, "documentWithCaptionMessage"), "message");
        if (child(inner, "documentMessage") != null) from.add("documentMessage", child(inner, "documentMessage"));
        for (var each : KINDS) {
            var part = child(from, each[0]);
            if (part == null) continue;
            var score = number(child(part, "contextInfo"), "forwardingScore") + (fromMe ? 0 : 1);
            part.remove("contextInfo"); // no quote, no mentions
            if (score > 0) part.add("contextInfo", Out.of("isForwarded", true, "forwardingScore", score));
            kind = each[1];
            message = Out.of(each[0], part);
            return;
        }
        throw new IllegalArgumentException(child(from, "liveLocationMessage") != null ? "a live location cannot be forwarded" : "this kind of message cannot be forwarded");
    }

    private static IllegalArgumentException once() { return new IllegalArgumentException("a view-once message cannot be forwarded"); }

    /** Makes room for a file that is uploaded anew. */
    void anew() {
        var part = child(message, kind + "Message");
        if (part == null || kindOf(message) == null) throw new IllegalArgumentException("this message has no attachment to upload");
        OF_THE_FILE.forEach(part::remove);
        part.addProperty("mediaKeyTimestamp", String.valueOf(Instant.now().getEpochSecond()));
    }
}
