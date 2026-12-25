package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.stanza.model.Stanza;
import com.github.auties00.cobalt.sync.*;
import com.github.auties00.cobalt.sync.crypto.DecryptedMutation;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.linked.sync.SyncPatchType;
import com.github.auties00.cobalt.wire.linked.sync.action.*;
import com.github.auties00.cobalt.wire.linked.sync.data.SyncdOperation;
import com.google.gson.*;

import java.time.Instant;
import java.util.*;

import static chatsgate.whatsappfx.cobalt.Commands.need;
import static chatsgate.whatsappfx.cobalt.Messages.*;

/** What the account's devices agree on: pins, archive, mutes, read marks, lists, contact names (chatstate.go, lists.go, contactsave.go). */
final class Settings {
    private static final int ACCEPT_S = 15;

    private final Session session;

    Settings(Session session) { this.session = session; }

    // ---- heard from the other devices

    void changed(String name, SyncActionValue entry, Instant time) {
        try {
            var index = JsonParser.parseString(name).getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList();
            var value = Body.readSetting(SyncActionValueSpec.encode(entry));
            var ts = time.getEpochSecond();
            switch (index.getFirst()) {
                case "pin_v1" -> state(index.get(1), Out.of("pinned", yes(child(value, "pinAction"), "pinned") ? ts : 0));
                case "archive" -> state(index.get(1), Out.of("archived", yes(child(value, "archiveChatAction"), "archived")));
                case "markChatAsRead" -> {
                    var action = child(value, "markChatAsReadAction");
                    var last = number(child(action, "messageRange"), "lastMessageTimestamp");
                    state(index.get(1), Out.of("read", yes(action, "read"), "ts", last == 0 ? ts : last));
                }
                case "mute" -> {
                    var action = child(value, "muteAction");
                    var end = !yes(action, "muted") ? 0 : number(action, "muteEndTimestamp") == 0 ? -1 : number(action, "muteEndTimestamp");
                    session.out.event("mute", Out.of("jid", index.get(1), "alt", other(index.get(1)), "muted", yes(action, "muted"), "muteEndTime", end));
                }
                case "contact" -> session.out.event("contact", Out.of("jid", index.get(1), "fullName", text(child(value, "contactAction"), "fullName")));
                case "label_edit" -> {
                    var action = child(value, "labelEditAction");
                    session.out.event("list", Out.of("id", index.get(1), "name", text(action, "name"), "type", text(action, "type").isEmpty() ? "NONE" : text(action, "type"),
                            "order", number(action, "orderIndex"), "deleted", yes(action, "deleted")));
                }
                case "label_jid" -> session.out.event("listchat", Out.of("id", index.get(1), "jid", index.get(2), "alt", other(index.get(2)), "on", yes(child(value, "labelAssociationAction"), "labeled")));
                case "favorites" -> favorites(child(value, "favoritesAction"));
                default -> { }
            }
        } catch (Exception error) {
            session.out.note("a changed setting could not be read: " + error);
        }
    }

    private void favorites(JsonObject action) {
        var jids = new JsonArray();
        if (action != null && action.has("favorites")) action.getAsJsonArray("favorites").forEach(each -> {
            var jid = text(each.getAsJsonObject(), "ID");
            jids.add(jid);
            if (!other(jid).isEmpty()) jids.add(other(jid));
        });
        session.out.event("favorites", Out.of("jids", jids));
    }

    /** A receipt of our own phone says that a chat was read there. */
    void readElsewhere(Stanza receipt) {
        var type = receipt.getAttributeAsString("type", "");
        var from = receipt.getAttributeAsJid("from").orElse(null);
        if (from == null || !type.equals("read-self") && !type.equals("read")) return;
        var many = from.hasGroupOrCommunityServer() || from.hasBroadcastServer();
        var sender = many ? receipt.getAttributeAsJid("participant").orElse(from) : from;
        var mine = isMe(session.store(), sender);
        if (type.equals("read") && !mine) return;
        var chat = many ? from : mine ? receipt.getAttributeAsJid("recipient").orElse(from.toUserJid()) : from.toUserJid();
        state(chat.toString(), Out.of("read", true, "ts", receipt.getAttributeAsLong("t", 0L)));
    }

    private void state(String jid, JsonObject state) {
        state.addProperty("jid", jid);
        if (!other(jid).isEmpty()) state.addProperty("alt", other(jid));
        session.out.event("chatstate", state);
    }

    /** The same person's other address: the number of a hidden id, the hidden id of a number. */
    private String other(String address) {
        var jid = Jid.of(address);
        return jid.hasLidServer() ? pn(session.store(), jid) : jid.hasUserServer() ? session.store().contactStore().findLidByPhone(jid).map(Jid::toString).orElse("") : "";
    }


    // ---- told to the other devices

    private void tell(SyncPatchType collection, int version, JsonObject value, String... index) {
        var now = Instant.now();
        value.addProperty("timestamp", String.valueOf(now.toEpochMilli()));
        var name = new Gson().toJson(index);
        var entry = new DecryptedMutation.Trusted(name, SyncActionValueSpec.decode(Body.writeSetting(value)), SyncdOperation.SET, now, version);
        var change = new SyncPendingMutation(entry, 0);
        session.linked().pushWebAppState(collection, List.of(change));
        // Cobalt only logs a refusal; an accepted change leaves the waiting list
        var waiting = session.store().syncStore();
        var end = System.nanoTime() + ACCEPT_S * 1_000_000_000L;
        while (waiting.findPendingMutations(collection).stream().anyMatch(each -> each.mutationId().equals(change.mutationId()))) {
            if (System.nanoTime() > end) {
                waiting.removePendingMutations(collection, List.of(change.mutationId()));
                throw new IllegalStateException("WhatsApp did not take the change");
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("stopped while waiting for WhatsApp");
            }
        }
        changed(name, SyncActionValueSpec.decode(Body.writeSetting(value)), now); // Cobalt tells only what others changed; Go tells its own too
    }

    /** The chat settings again. Cobalt reports also those of a first read, so nothing is missing that would have to be told once more. */
    JsonObject resync() {
        session.linked().pullWebAppState(SyncPatchType.REGULAR_LOW, SyncPatchType.REGULAR_HIGH, SyncPatchType.REGULAR);
        return Out.of("resynced", 3);
    }

    JsonObject pin(JsonObject args) {
        var pinned = yes(args, "pinned");
        tell(SyncPatchType.REGULAR_LOW, 5, Out.of("pinAction", Out.of("pinned", pinned)), "pin_v1", Jid.of(need(args, "chat")).toString());
        return Out.of("pinned", pinned);
    }

    /** Marks a chat read or unread on our own devices; nobody else is told. */
    JsonObject mark(JsonObject args) {
        var chat = Jid.of(need(args, "chat"));
        var range = Out.of("lastMessageTimestamp", String.valueOf(text(args, "id").isEmpty() ? Instant.now().getEpochSecond() : number(args, "ts")));
        if (!text(args, "id").isEmpty()) {
            var mine = yes(args, "fromMe");
            var key = Out.of("remoteJID", chat.toString(), "ID", text(args, "id"), "fromMe", mine);
            if (chat.hasGroupOrCommunityServer() && !mine) key.addProperty("participant", Jid.of(need(args, "sender")).toUserJid().toString());
            range.add("messages", Out.GSON.toJsonTree(List.of(Out.of("key", key, "timestamp", text(args, "ts")))));
        }
        tell(SyncPatchType.REGULAR_LOW, 3, Out.of("markChatAsReadAction", Out.of("read", yes(args, "read"), "messageRange", range)), "markChatAsRead", chat.toString());
        return Out.of("read", yes(args, "read"));
    }

    JsonObject star(JsonObject args) {
        var chat = Jid.of(need(args, "chat"));
        var sender = text(args, "sender").isEmpty() ? chat : Jid.of(text(args, "sender"));
        tell(SyncPatchType.REGULAR_HIGH, 2, Out.of("starAction", Out.of("starred", yes(args, "starred"))), "star", chat.toString(), need(args, "id"), yes(args, "fromMe") ? "1" : "0",
                chat.user().equals(sender.user()) ? "0" : sender.toString());
        return Out.of("starred", yes(args, "starred"));
    }

    JsonObject list(JsonObject args) {
        tell(SyncPatchType.REGULAR, 3, Out.of("labelAssociationAction", Out.of("labeled", yes(args, "on"))), "label_jid", need(args, "list"), Jid.of(need(args, "chat")).toString());
        return Out.of("on", yes(args, "on"));
    }

    /** Saves a person under a name, on the phone too. WhatsApp files it under the phone number. */
    JsonObject contact(JsonObject args) {
        var full = text(args, "name").strip().replaceAll("\\s+", " ");
        if (full.isEmpty()) throw new IllegalArgumentException("a contact needs a name");
        var asked = Jid.of(need(args, "jid")).toUserJid();
        if (!asked.hasUserServer() && !asked.hasLidServer()) throw new IllegalArgumentException(asked + " is not a person");
        var phone = asked.hasUserServer() ? asked.toString() : other(asked.toString());
        if (phone.isEmpty()) throw new IllegalArgumentException("this person's phone number is not known, and WhatsApp saves contacts by number");
        var first = full.split(" ")[0];
        var action = Out.of("fullName", full, "firstName", first, "saveOnPrimaryAddressbook", true);
        var lid = asked.hasLidServer() ? asked.toString() : other(phone);
        if (!lid.isEmpty()) action.addProperty("lidJID", lid);
        tell(SyncPatchType.CRITICAL_UNBLOCK_LOW, 2, Out.of("contactAction", action), "contact", phone);
        var contacts = session.store().contactStore();
        var who = contacts.findContactByJid(Jid.of(phone)).orElseGet(() -> contacts.addNewContact(Jid.of(phone)));
        who.setFullName(full);
        who.setShortName(first);
        return Out.of("jid", phone, "fullName", full, "firstName", first);
    }
}
