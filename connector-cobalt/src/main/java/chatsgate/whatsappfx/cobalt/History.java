package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.core.message.MessageKeyBuilder;
import com.github.auties00.cobalt.wire.linked.chat.ChatMessageInfoBuilder;
import com.github.auties00.cobalt.wire.linked.message.*;
import com.github.auties00.cobalt.message.send.id.*;
import com.google.gson.*;

import java.io.IOException;
import java.util.*;

import static chatsgate.whatsappfx.cobalt.Commands.need;
import static chatsgate.whatsappfx.cobalt.Messages.*;

/** What the phone hands over of the past, and asking it for more of one chat (events.go, commands.go). */
final class History {
    private static final int COUNT = 50;
    private static final List<String> STATE = List.of("archived", "pinned", "muteEndTime", "unreadCount", "markedUnread", "mediaVisibility", "lastMsgTs");

    private final Session session;

    History(Session session) { this.session = session; }

    /** One part of the history. Its chats are taken one by one: a part can hold many megabytes. */
    void part(byte[] bytes) {
        try {
            var part = Body.readHistory(bytes);
            var about = part.about();
            var type = text(about, "syncType").isEmpty() ? "INITIAL_BOOTSTRAP" : text(about, "syncType");
            session.out.event("historymeta", Out.of("syncType", type, "progress", number(about, "progress"), "chunkOrder", number(about, "chunkOrder"), "conversations", part.chats().size()));
            // Cobalt does not read it from here; with it a person can be written to who never wrote to us
            if (about.has("nctSalt")) session.store().accountStore().setNotificationContentTokenSalt(Base64.getDecoder().decode(text(about, "nctSalt")));
            if (about.has("pushnames")) about.getAsJsonArray("pushnames").forEach(each -> session.out.event("contact",
                    Out.of("jid", text(each.getAsJsonObject(), "ID"), "pushName", text(each.getAsJsonObject(), "pushname"))));
            for (var chat : part.chats()) chat(Body.readChat(chat), type.equals("ON_DEMAND"));
        } catch (IOException | RuntimeException error) {
            session.out.note("history: a part could not be read: " + error);
        }
    }

    private void chat(JsonObject chat, boolean asked) {
        Jid jid;
        try {
            jid = Jid.of(text(chat, "ID"));
        } catch (RuntimeException error) {
            session.out.note("history: unparseable chat id \"" + text(chat, "ID") + "\": " + error.getMessage());
            return;
        }
        var messages = chat.has("messages") ? chat.getAsJsonArray("messages") : new JsonArray();
        var row = Out.of("jid", jid.toString(), "name", text(chat, "name"), "mediaVisibility", text(chat, "mediaVisibility").isEmpty() ? "DEFAULT" : text(chat, "mediaVisibility"),
                "archived", yes(chat, "archived"), "pinned", number(chat, "pinned"), "muteEndTime", number(chat, "muteEndTime"), "unreadCount", number(chat, "unreadCount"),
                "markedUnread", yes(chat, "markedAsUnread"), "lastMsgTs", number(chat, "lastMsgTimestamp"), "readOnly", yes(chat, "readOnly"),
                "endOfHistory", yes(chat, "endOfHistoryTransfer"), "messages", messages.size(), "pn", pn(session.store(), jid));
        if (asked) STATE.forEach(row::remove); // older messages asked for one chat say nothing about its state: absent is not "unpinned and read"
        session.out.event("chat", row);
        var unreadable = 0;
        for (var each : messages) {
            try {
                session.out.event("message", message(jid, child(each.getAsJsonObject(), "message")));
            } catch (RuntimeException error) {
                unreadable++;
            }
        }
        if (unreadable > 0) session.out.note("history: " + unreadable + " message(s) of one chat could not be read");
    }

    /** A message as a phone keeps it: who wrote it is said in other places than in a message that arrives. */
    private JsonObject message(Jid chat, JsonObject kept) {
        var key = child(kept, "key");
        var fromMe = yes(key, "fromMe");
        var account = session.store().accountStore();
        var author = text(kept, "originalSelfAuthorUserJIDString");
        var member = text(kept, "participant").isEmpty() ? text(key, "participant") : text(kept, "participant");
        Jid sender;
        if (fromMe) sender = !author.isEmpty() ? Jid.of(author) : (chat.hasLidServer() ? account.lid() : account.jid()).orElseThrow().toUserJid();
        else if (chat.hasUserServer() || chat.hasLidServer() || chat.hasNewsletterServer() || chat.hasBotServer()) sender = chat;
        else if (!member.isEmpty()) sender = Jid.of(member);
        else throw new IllegalArgumentException("no sender");
        var marks = new HashSet<String>();
        var id = text(key, "ID");
        var body = child(kept, "message") == null ? null : unwrap(child(kept, "message"), marks);
        var changed = child(body, "protocolMessage");
        if (text(changed, "type").equals("MESSAGE_EDIT")) { // the phone keeps the new text under the old message's name
            id = text(child(changed, "key"), "ID");
            body = child(changed, "editedMessage");
        }
        var row = payload("history", chat, sender, fromMe, id, number(kept, "messageTimestamp"), text(kept, "pushName"), "", body);
        row.addProperty("isGroup", chat.hasGroupOrCommunityServer());
        pns(session.store(), row, chat, sender);
        marks.forEach(mark -> row.addProperty(mark, true));
        return row;
    }

    /** Asks the phone for older messages of a chat than the one named; they come as a part of the history. */
    JsonObject request(JsonObject args) {
        var count = number(args, "count") <= 0 ? COUNT : (int) number(args, "count");
        var self = session.store().accountStore().jid().orElseThrow();
        // the field is called milliseconds and holds seconds
        var body = Out.of("protocolMessage", Out.of("type", "PEER_DATA_OPERATION_REQUEST_MESSAGE", "peerDataOperationRequestMessage", Out.of(
                "peerDataOperationRequestType", "HISTORY_SYNC_ON_DEMAND", "historySyncOnDemandRequest", Out.of("chatJID", Jid.of(need(args, "chat")).toString(),
                        "oldestMsgID", text(args, "id"), "oldestMsgFromMe", yes(args, "fromMe"), "onDemandMsgCount", count, "oldestMsgTimestampMS", String.valueOf(number(args, "ts"))))));
        var id = MessageIdGenerator.generate(MessageIdVersion.V2, self);
        var key = new MessageKeyBuilder().id(id).parentJid(self.toUserJid()).senderJid(self).build();
        session.linked().sendPeerMessage(self.toUserJid(), new ChatMessageInfoBuilder().key(key).message(LinkedMessageContainerSpec.decode(Body.write(body))).build());
        return Out.of("requestId", id, "count", count);
    }
}
