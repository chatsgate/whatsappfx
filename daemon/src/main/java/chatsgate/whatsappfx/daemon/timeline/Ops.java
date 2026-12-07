package chatsgate.whatsappfx.daemon.timeline;

import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.num;
import static chatsgate.whatsappfx.core.Json.obj;
import static chatsgate.whatsappfx.core.Json.str;

/**
 * A reaction, an edit or a delete-for-everyone, recognised in a message body. WhatsApp sends each as a message of its own that
 * names its target by id: a reactionMessage, or a protocolMessage of type REVOKE or MESSAGE_EDIT (bare, or inside editedMessage as
 * whatsmeow's own BuildEdit wraps it). Anything else is not an op (null).
 */
public final class Ops {

    private Ops() {}

    /** {@code tsSeconds} is the carrying message's time, used when the body names none of its own. */
    public static Op of(String id, boolean fromMe, String actor, long tsSeconds, JsonObject body) {
        if (body == null) return null;
        var reaction = obj(body, "reactionMessage");
        if (reaction != null) {
            var target = str(obj(reaction, "key"), "ID");
            var emoji = str(reaction, "text");
            return target == null ? null : op(id, OpKind.REACT, target, fromMe, actor, ms(reaction, "senderTimestampMS", tsSeconds), emoji == null ? "" : emoji);
        }
        var p = protocol(body);
        var target = str(obj(p, "key"), "ID");
        if (target == null) return null;
        return switch (String.valueOf(str(p, "type"))) {
            case "REVOKE", "0" -> op(id, OpKind.REVOKE, target, fromMe, actor, tsSeconds * 1000, null);
            case "MESSAGE_EDIT", "14" -> {
                var text = Bodies.text(obj(p, "editedMessage"));
                yield text == null ? null : op(id, OpKind.EDIT, target, fromMe, actor, ms(p, "timestampMS", tsSeconds), text);
            }
            default -> null;
        };
    }

    static JsonObject protocol(JsonObject body) {
        var p = obj(body, "protocolMessage");
        return p != null ? p : obj(obj(obj(body, "editedMessage"), "message"), "protocolMessage");
    }

    static long ms(JsonObject o, String k, long fallbackSeconds) {
        try {
            var v = num(o, k);
            return v != null && v > 0 ? v : fallbackSeconds * 1000;
        } catch (RuntimeException e) {
            return fallbackSeconds * 1000;
        }
    }

    static Op op(String id, OpKind kind, String target, boolean fromMe, String actor, long ts, String text) {
        return new Op().id(id).kind(kind).target(target).fromMe(fromMe).actor(fromMe ? "me" : actor).ts(ts).text(text);
    }
}
