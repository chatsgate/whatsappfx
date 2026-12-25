package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.linked.message.LinkedMessageContainerSpec;
import com.google.gson.*;

import java.util.*;

import static chatsgate.whatsappfx.cobalt.Messages.*;

/** The commands of the contract (commands.go), as far as they are done. */
final class Commands {
    private static final Set<String> NEEDS_LOGIN = Set.of("send.text", "reply", "edit", "delete", "react", "groups", "group.info", "group.members", "group.create", "group.leave", "contacts", "resolve", "contact.info",
            "chat.pin", "chat.mark", "star", "list.set", "contact.save", "appstate.resync", "history.request", "media.download", "media.retry", "send.media", "forward", "profile.picture", "call.reject", "call.accept", "call.place", "call.hangup", "call.mute");

    private final Session session;
    private final People people;
    private final Settings settings;
    private final Pictures pictures;

    Commands(Session session) {
        this.session = session;
        this.people = new People(session);
        this.settings = new Settings(session);
        this.pictures = new Pictures(session, session.spool);
    }

    void handle(String id, String cmd, JsonObject args) {
        try {
            if (NEEDS_LOGIN.contains(cmd)) session.linked();
            if (cmd.startsWith("call.") && !cmd.equals("call.reject") && !session.callsLive) throw new IllegalStateException("calls are off in this connector (start it with --calls=live)");
            session.out.ok(id, answer(cmd, args));
        } catch (Throwable error) {
            session.out.fail(id, error);
        }
    }

    private JsonElement answer(String cmd, JsonObject args) throws Exception {
        return switch (cmd) {
            case "status" -> session.status();
            case "connect" -> { session.connect(); yield session.status(); }
            case "disconnect" -> { session.stayOffline(); yield session.status(); }
            case "logout" -> session.forget(yes(args, "local"));
            case "pair.code" -> session.pairByNumber(Messages.text(args, "phone"));
            case "pair.qr" -> { session.pairByCode(); yield Out.of("started", true, "method", "qr"); }
            case "send.text" -> sent(args, "text", Out.of("conversation", need(args, "text")));
            case "reply" -> {
                var answer = sent(args, "text", Out.of("extendedTextMessage", Out.of("text", need(args, "text"), "contextInfo", quote(args))));
                answer.addProperty("quoted", need(args, "quoteId"));
                yield answer;
            }
            case "react" -> sent(args, "reaction", Out.of("reactionMessage", Out.of("key", key(args), "text", Messages.text(args, "emoji"),
                    "senderTimestampMS", String.valueOf(System.currentTimeMillis()))));
            case "delete" -> changed(args, "deleted", Out.of("protocolMessage", Out.of("key", mine(args), "type", "REVOKE")));
            case "edit" -> changed(args, "edited", Out.of("editedMessage", Out.of("message", Out.of("protocolMessage", Out.of("key", mine(args), "type", "MESSAGE_EDIT",
                    "editedMessage", Out.of("conversation", need(args, "text")), "timestampMS", String.valueOf(System.currentTimeMillis()))))));
            case "groups" -> people.groups();
            case "group.info" -> people.group(Jid.of(need(args, "jid")));
            case "group.members" -> people.members(args);
            case "group.create" -> people.create(need(args, "name"), args);
            case "group.leave" -> people.leave(Jid.of(need(args, "jid")));
            case "contacts" -> people.contacts();
            case "resolve" -> people.resolve(args);
            case "contact.info" -> people.card(Jid.of(need(args, "jid")));
            case "chat.pin" -> settings.pin(args);
            case "chat.mark" -> settings.mark(args);
            case "star" -> settings.star(args);
            case "list.set" -> settings.list(args);
            case "appstate.resync" -> settings.resync();
            case "contact.save" -> settings.contact(args);
            case "history.request" -> new History(session).request(args);
            case "media.download" -> session.media.download(args);
            case "media.retry" -> session.media.again(args);
            case "call.reject" -> session.calls.reject(args);
            case "call.accept" -> session.calls.talks.accept(args);
            case "call.place" -> session.calls.talks.place(args);
            case "call.hangup" -> session.calls.talks.hangUp(args);
            case "call.mute" -> session.calls.talks.mute(args);
            case "profile.picture" -> pictures.get(args);
            case "send.media" -> {
                var file = new Attachment(args, text(args, "quoteId").isEmpty() ? null : quote(args));
                session.media.upload(file.message, file.holder(), file.file);
                var answer = sent(args, "media", file.message, file.file.toString());
                answer.addProperty("kind", file.kind);
                answer.addProperty("mimetype", file.mimetype);
                if (!text(args, "quoteId").isEmpty()) answer.addProperty("quoted", text(args, "quoteId"));
                yield answer;
            }
            case "forward" -> {
                var on = new Forward(Objects.requireNonNull(child(args, "body"), "body is required"), yes(args, "fromMe"));
                var file = text(args, "path");
                if (!file.isEmpty()) {
                    on.anew();
                    session.media.upload(on.message, on.kind, java.nio.file.Path.of(file));
                }
                var answer = sent(args, Messages.kindOf(on.message) == null ? "text" : "media", on.message, file.isEmpty() ? text(args, "local") : file);
                answer.addProperty("kind", on.kind);
                answer.addProperty("uploaded", !file.isEmpty());
                yield answer;
            }
            default -> throw new IllegalArgumentException("unknown command: " + cmd);
        };
    }

    static String need(JsonObject args, String name) {
        var value = Messages.text(args, name);
        if (value.isEmpty()) throw new IllegalArgumentException(name + " is required");
        return value;
    }

    private static JsonObject mine(JsonObject args) { return Out.of("remoteJID", need(args, "chat"), "fromMe", true, "ID", need(args, "id")); }

    private JsonObject key(JsonObject args) {
        var chat = Jid.of(need(args, "chat"));
        var sender = Messages.text(args, "sender").isEmpty() ? chat : Jid.of(args.get("sender").getAsString());
        var fromMe = Messages.isMe(session.store(), sender);
        var key = Out.of("remoteJID", chat.toString(), "fromMe", fromMe, "ID", need(args, "id"));
        if (!fromMe && !chat.hasUserServer() && !chat.hasLidServer()) key.addProperty("participant", sender.toUserJid().toString());
        return key;
    }

    static JsonObject quote(JsonObject args) {
        var quote = Out.of("stanzaID", need(args, "quoteId"));
        if (!Messages.text(args, "quoteSender").isEmpty()) quote.addProperty("participant", Jid.of(args.get("quoteSender").getAsString()).toUserJid().toString());
        var body = child(args, "quoteBody");
        if (body != null) try {
            Body.write(body);
            quote.add("quotedMessage", body);
        } catch (RuntimeException unusable) {
            Out.log("quote: quoted body unusable, sending without it: " + unusable.getMessage());
        }
        return quote;
    }

    private JsonObject changed(JsonObject args, String what, JsonObject body) throws Exception {
        var answer = sent(args, "text", body);
        answer.addProperty("id", need(args, "id"));
        answer.addProperty(what, true);
        return answer;
    }

    /** Sends a message and reports it as the app would hear of one sent on the phone: WhatsApp tells our other devices, never us. */
    private JsonObject sent(JsonObject args, String type, JsonObject body) throws Exception { return sent(args, type, body, ""); }

    private JsonObject sent(JsonObject args, String type, JsonObject body, String file) throws Exception {
        var chat = Jid.of(need(args, "chat"));
        var client = session.linked();
        var store = session.store();
        var to = chat.hasUserServer() ? store.contactStore().findLidByPhone(chat).orElse(chat) : chat; // by the hidden id when it is known, as whatsmeow does
        var id = client.sendMessage(to, LinkedMessageContainerSpec.decode(Body.write(body))).id().orElseThrow();
        var ts = session.sentAt(id);
        var payload = Messages.payload("sent", chat, store.accountStore().jid().orElseThrow(), true, id, ts, store.accountStore().name().orElse(""), type, body);
        Messages.pns(store, payload, chat, null);
        if (!file.isEmpty() && child(payload, "media") != null) child(payload, "media").addProperty("sentFrom", file);
        session.out.event("message", payload);
        return Out.of("id", id, "ts", ts);
    }
}
