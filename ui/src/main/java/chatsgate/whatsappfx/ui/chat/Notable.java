package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.daemon.timeline.OpKind;
import chatsgate.whatsappfx.daemon.timeline.Ops;
import com.google.gson.JsonObject;

import static chatsgate.whatsappfx.core.Json.obj;

/**
 * What an arriving message is worth telling: something said (a notice, an unread), a reaction to one of this number's messages (a
 * notice, as WhatsApp gives one, but no unread), or quiet: a reaction to someone else's, its removal, an edit, a delete, protocol
 * traffic with nothing in it.
 */
enum Notable {
    CONTENT, REACTION, QUIET;

    static Notable of(JsonObject d) {
        var body = obj(d, "body");
        var op = Ops.of(Json.str(d, "id"), false, Json.str(d, "sender"), 0, body);
        if (op != null) {
            var toMe = Boolean.TRUE.equals(Json.bool(obj(obj(body, "reactionMessage"), "key"), "fromMe"));
            return op.kind() == OpKind.REACT && toMe && !op.text().isBlank() ? REACTION : QUIET;
        }
        var text = Json.str(d, "text");
        var said = text != null && !text.isBlank() || obj(d, "media") != null || Json.str(d, "mediaType") != null;
        return said ? CONTENT : QUIET;
    }

    static String reaction(JsonObject d) {
        return "Reacted " + Json.str(obj(obj(d, "body"), "reactionMessage"), "text") + " to your message";
    }
}
