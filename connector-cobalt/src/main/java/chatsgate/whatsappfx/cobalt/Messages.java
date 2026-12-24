package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.stanza.model.Stanza;
import com.github.auties00.cobalt.store.linked.LinkedWhatsAppStore;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.google.gson.JsonObject;

import java.util.*;

/** The "message" event: what arrived, and what this device sent, in the fields of the Go connector (message.go). */
final class Messages {
    /** What WhatsApp wraps around the content, from the outside in, and the mark each leaves on the event. */
    private static final List<String[]> WRAPS = List.of(new String[]{"deviceSentMessage"}, new String[]{"botInvokeMessage"}, new String[]{"ephemeralMessage"},
            new String[]{"viewOnceMessage", "viewOnce"}, new String[]{"viewOnceMessageV2", "viewOnce"}, new String[]{"viewOnceMessageV2Extension", "viewOnce"},
            new String[]{"spoilerMessage"}, new String[]{"groupMentionedMessage"}, new String[]{"audioStickerMessage"}, new String[]{"lottieStickerMessage"},
            new String[]{"documentWithCaptionMessage"}, new String[]{"editedMessage", "edit"});
    private static final List<String> MEDIA = List.of("image", "video", "audio", "document", "sticker");

    private Messages() {}

    static JsonObject child(JsonObject from, String name) {
        return from != null && from.has(name) && from.get(name).isJsonObject() ? from.getAsJsonObject(name) : null;
    }

    static String text(JsonObject from, String name) { return from != null && from.has(name) ? from.get(name).getAsString() : ""; }

    static JsonObject unwrap(JsonObject raw, Set<String> marks) {
        var message = raw;
        for (var wrap : WRAPS) {
            var inner = child(child(message, wrap[0]), "message");
            if (inner == null) continue;
            message = inner;
            if (wrap.length > 1) marks.add(wrap[1]);
        }
        if (raw.has("messageContextInfo") && !message.has("messageContextInfo")) message.add("messageContextInfo", raw.get("messageContextInfo"));
        return message;
    }

    static boolean yes(JsonObject from, String name) { return from != null && from.has(name) && from.get(name).getAsBoolean(); }

    static long number(JsonObject from, String name) { return text(from, name).isEmpty() ? 0 : Long.parseUnsignedLong(text(from, name)); }

    static String textOf(JsonObject message) {
        if (message == null) return "";
        if (message.has("conversation")) return text(message, "conversation");
        for (var each : new String[][]{{"extendedTextMessage", "text"}, {"imageMessage", "caption"}, {"videoMessage", "caption"}, {"documentMessage", "caption", "title"},
                {"reactionMessage", "text"}, {"pollCreationMessage", "name"}, {"buttonsResponseMessage", "selectedDisplayText"}, {"listResponseMessage", "title"}}) {
            var part = child(message, each[0]);
            if (part == null) continue;
            var first = text(part, each[1]);
            return first.isEmpty() && each.length > 2 ? text(part, each[2]) : first;
        }
        return "";
    }

    /** The kind of its attachment, or null. */
    static String kindOf(JsonObject message) {
        return MEDIA.stream().filter(kind -> child(message, kind + "Message") != null).findFirst().orElse(null);
    }

    private static JsonObject mediaOf(JsonObject message) {
        var kind = message == null ? null : kindOf(message);
        if (kind == null) return null;
        var part = child(message, kind + "Message");
        var size = text(part, "fileLength");
        var media = Out.of("kind", kind, "mimetype", text(part, "mimetype"), "size", size.isEmpty() ? 0 : Long.parseUnsignedLong(size),
                "sha256", text(part, "fileSHA256"), "expired", text(part, "directPath").isEmpty());
        if (kind.equals("document") && !text(part, "fileName").isEmpty()) media.addProperty("filename", text(part, "fileName"));
        return media;
    }

    static String pn(LinkedWhatsAppStore store, Jid jid) {
        return jid.hasLidServer() ? store.contactStore().findPhoneByLid(jid.toUserJid()).map(phone -> phone.withDevice(jid.device()).toString()).orElse("") : "";
    }

    static JsonObject payload(String source, Jid chat, Jid sender, boolean fromMe, String id, long ts, String pushName, String type, JsonObject body) {
        var payload = Out.of("source", source, "chat", chat.toString(), "sender", sender.toString(), "fromMe", fromMe,
                "isGroup", chat.hasGroupOrCommunityServer() || chat.hasBroadcastServer(), "id", id, "ts", ts, "pushName", pushName, "type", type, "text", textOf(body));
        payload.add("body", body);
        var media = mediaOf(body);
        if (media != null) payload.add("media", media);
        return payload;
    }

    /** A message that arrived, from its stanza and its decrypted bytes. */
    static JsonObject received(LinkedWhatsAppStore store, Stanza stanza, byte[] plaintext) throws Exception {
        var from = stanza.getAttributeAsJid("from").orElseThrow();
        var many = from.hasGroupOrCommunityServer() || from.hasBroadcastServer();
        var sender = many ? stanza.getAttributeAsJid("participant").orElseThrow() : from;
        var fromMe = isMe(store, sender);
        var chat = many ? from : fromMe ? stanza.getAttributeAsJid("recipient").orElse(from.toUserJid()) : from.toUserJid();
        var marks = new HashSet<String>();
        var body = unwrap(Body.read(plaintext), marks);
        var payload = payload("live", chat, sender, fromMe, stanza.getAttributeAsString("id", ""), stanza.getAttributeAsLong("t", 0L),
                stanza.getAttributeAsString("notify", ""), stanza.getAttributeAsString("type", ""), body);
        stanza.streamChildren().map(child -> child.getAttributeAsString("mediatype", "")).filter(each -> !each.isEmpty())
                .reduce((_, last) -> last).ifPresent(kind -> payload.addProperty("mediaType", kind));
        alt(stanza, many, fromMe, sender).ifPresent(alt -> payload.addProperty("senderAlt", alt.toString()));
        pns(store, payload, chat, sender);
        marks.forEach(mark -> payload.addProperty(mark, true));
        return payload;
    }

    private static Optional<Jid> alt(Stanza stanza, boolean many, boolean fromMe, Jid sender) {
        var alt = many ? stanza.getAttributeAsJid("participant_pn").or(() -> "lid".equals(stanza.getAttributeAsString("addressing_mode", ""))
                ? Optional.empty() : stanza.getAttributeAsJid("participant_lid"))
                : fromMe ? Optional.<Jid>empty() : stanza.getAttributeAsJid(sender.hasLidServer() ? "sender_pn" : "sender_lid");
        return alt.map(jid -> jid.device() == 0 ? jid.withDevice(sender.device()) : jid);
    }

    static void pns(LinkedWhatsAppStore store, JsonObject payload, Jid chat, Jid sender) {
        if (!pn(store, chat).isEmpty()) payload.addProperty("chatPn", pn(store, chat));
        if (sender != null && !pn(store, sender).isEmpty()) payload.addProperty("senderPn", pn(store, sender));
    }

    static boolean isMe(LinkedWhatsAppStore store, Jid jid) {
        var account = store.accountStore();
        return account.jid().filter(own -> own.user().equals(jid.user())).isPresent() || account.lid().filter(own -> own.user().equals(jid.user())).isPresent();
    }
}
