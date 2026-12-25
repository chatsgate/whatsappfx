package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.stanza.model.*;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.linked.call.*;
import com.google.gson.*;

import java.time.Instant;
import java.util.*;

import static chatsgate.whatsappfx.cobalt.Commands.need;

/** Tells the app of calls: that one rings, was taken elsewhere, ended or was refused; and refuses one (calls.go). The call itself is in {@link Talks}. */
final class Calls {
    private final Session session;
    final Talks talks;

    Calls(Session session) {
        this.session = session;
        this.talks = new Talks(session);
    }

    void heard(Stanza stanza) {
        var children = stanza.streamChildren().toList();
        if (children.size() != 1) return;
        var what = children.getFirst();
        var known = !text(what, "call-id").isEmpty();
        switch (what.description()) {
            case "offer" -> {
                var reason = text(what, "terminate_reason");
                if (text(what, "is_call_ended").equals("1") || !reason.isEmpty()) { // it came while we were away and is over
                    if (reason.equals("accepted_elsewhere")) tell("accept", stanza, what, "", "elsewhere", "");
                    else tell("terminate", stanza, what, "", reason, "");
                } else {
                    var video = what.getChild("video").isPresent();
                    tell("offer", stanza, what, video ? "video" : "audio", "", text(stanza, "platform"));
                    if (session.callsLive) talks.rings(text(what, "call-id"), what.getAttributeAsJid("group-jid").or(() -> what.getAttributeAsJid("call-creator").map(Jid::toUserJid)).orElseThrow().toString(), video);
                }
            }
            case "offer_notice" -> tell("offer", stanza, what, text(what, "media"), text(what, "type"), "");
            case "accept" -> tell("accept", stanza, what, "", "", text(stanza, "platform"));
            case "terminate" -> { if (known) tell("terminate", stanza, what, "", text(what, "reason"), ""); }
            case "reject" -> {
                // a single device that cannot take the call says so for itself; the person has not refused
                var device = stanza.getAttributeAsJid("from").filter(from -> from.device() != 0).isPresent();
                if (known) tell(device && !text(what, "reason").isEmpty() ? "devreject" : "reject", stanza, what, "", "", "");
            }
            default -> { }
        }
        talks.heard(stanza, what);
    }

    private void tell(String state, Stanza stanza, Stanza what, String media, String detail, String platform) {
        var from = stanza.getAttributeAsJid("from").orElseThrow();
        var creator = what.getAttributeAsJid("call-creator").orElseThrow().toUserJid();
        var group = what.getAttributeAsJid("group-jid").orElse(null);
        var alt = what.getAttributeAsJid(creator.hasLidServer() ? "caller_pn" : "caller_lid").map(Jid::toUserJid).orElse(null);
        var store = session.store();
        var id = text(what, "call-id");
        var placed = talks.placedTo(id);
        var fromMe = placed != null || Messages.isMe(store, creator);
        var chat = group != null ? group : placed != null ? Jid.of(placed) : fromMe && !Messages.isMe(store, from) ? from.toUserJid() : creator;
        var call = Out.of("callId", id, "state", state, "from", from.toString());
        if (!media.isEmpty()) call.addProperty("media", media);
        if (!detail.isEmpty()) call.addProperty("detail", detail);
        if (!platform.isEmpty()) call.addProperty("platform", platform);
        if (alt != null) call.addProperty("creatorAlt", alt.toString());
        var row = Out.of("source", "live", "chat", chat.toString(), "sender", creator.toString(), "fromMe", fromMe, "isGroup", group != null, "id", "call-" + id + "-" + state,
                "ts", stanza.getAttributeAsLong("t", 0L), "type", "call", "text", words(state, media, detail), "call", call);
        var number = alt != null && alt.hasUserServer() ? alt.toString() : "";
        var chatPn = Messages.pn(store, chat);
        if (chatPn.isEmpty() && !fromMe) chatPn = number; // of a call of ours the creator's number is our own
        if (!chatPn.isEmpty() && group == null) row.addProperty("chatPn", chatPn);
        var senderPn = Messages.pn(store, creator);
        if (senderPn.isEmpty()) senderPn = number;
        if (!senderPn.isEmpty()) row.addProperty("senderPn", senderPn);
        session.out.event("call", row);
    }

    /** A call placed here, its begin and its end: WhatsApp tells this device nothing of what it did itself. */
    void placed(Talk talk, String state, String detail) {
        var store = session.store();
        var self = store.accountStore().jid().orElseThrow().toUserJid().toString();
        var media = state.equals("offer") ? "audio" : "";
        var call = Out.of("callId", talk.id, "state", state, "from", self);
        if (!media.isEmpty()) call.addProperty("media", media);
        if (!detail.isEmpty()) call.addProperty("detail", detail);
        var row = Out.of("source", "live", "chat", talk.chat, "sender", self, "fromMe", true, "isGroup", false, "id", "call-" + talk.id + "-" + state, "ts", System.currentTimeMillis() / 1000,
                "type", "call", "text", words(state, media, detail), "call", call);
        var number = Messages.pn(store, Jid.of(talk.chat));
        if (!number.isEmpty()) row.addProperty("chatPn", number);
        session.out.event("call", row);
    }

    private static String words(String state, String media, String detail) { return (media.isEmpty() ? "" : media + " ") + "call " + state + (detail.isEmpty() ? "" : " (" + detail + ")"); }

    private static String text(Stanza stanza, String name) { return stanza.getAttributeAsString(name, ""); }

    /** Declines a call, as the red button of the phone does. */
    JsonObject reject(JsonObject args) {
        var from = Jid.of(need(args, "from")).toUserJid();
        var id = need(args, "callId");
        if (talks.declined(id)) return Out.of("rejected", id, "from", from.toString(), "via", "calls");
        decline(id, from);
        return Out.of("rejected", id, "from", from.toString());
    }

    void decline(String id, Jid from) {
        if (session.store().chatStore().findCallById(id).isPresent()) {
            session.linked().rejectCall(new IncomingCall(id, from, from, Instant.now(), false, false, null, false), CallEndReason.REJECTED);
            return;
        }
        var self = session.linked().store().accountStore().jid().orElseThrow().toUserJid();
        session.linked().sendNodeWithNoResponse(new StanzaBuilder().description("call").attribute("id", UUID.randomUUID().toString().replace("-", "").toUpperCase()).attribute("from", self).attribute("to", from)
                .content(new StanzaBuilder().description("reject").attribute("call-id", id).attribute("call-creator", from).attribute("count", "0").build()).build());
    }
}
