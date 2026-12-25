package chatsgate.whatsappfx.android;

import com.github.auties00.cobalt.store.linked.protobuf.persistent.whatsmeow.SqliteFile;
import com.google.gson.*;

import module java.base;

import static chatsgate.whatsappfx.android.AndroidBackup.*;

/** Tells one row of the backup's messages as the message event it stands for; the body has the names a live connector gives it. */
final class Messages {
    // The ids of what this importer makes up: a backup keeps the result of an edit or a delete, not the message that did it, so each gets a stable id of its own that a re-run reproduces.
    private static final String DELETED = "imp-del-", EDITED = "imp-edit-";
    private static final Map<String, String> MIME = Map.of("image", "image/jpeg", "video", "video/mp4", "audio", "audio/ogg; codecs=opus", "sticker", "image/webp", "document", "application/octet-stream");

    private final AndroidBackup backup;
    private final Names names;
    private final String own;
    private final MediaFinder files;
    private final Row.Finder message, media, quoted, forwarded, edited, revoked, location, system, call;
    private final Map<Long, List<String>> cards, options;

    Messages(AndroidBackup backup, SqliteFile db, Names names, String own, MediaFinder files) throws IOException {
        this.backup = backup;
        this.names = names;
        this.own = own;
        this.files = files;
        message = Row.finder(db, "message", "_id");
        media = beside(db, "message_media");
        quoted = beside(db, "message_quoted");
        forwarded = beside(db, "message_forwarded");
        edited = beside(db, "message_edit_info");
        revoked = beside(db, "message_revoked");
        location = beside(db, "message_location");
        system = beside(db, "message_system");
        call = beside(db, "message_call_log");
        cards = strings(db, "message_vcard", "vcard");
        options = strings(db, "message_poll_option", "option_name");
    }

    /** A table with one row for some of the messages. */
    private static Row.Finder beside(SqliteFile db, String table) throws IOException { return Row.finder(db, table, "message_row_id"); }

    private static Map<Long, List<String>> strings(SqliteFile db, String table, String column) throws IOException {
        var all = new HashMap<Long, List<String>>();
        if (!db.has(table)) return all;
        var row = new Row(db, table);
        Row.each(row, () -> {
            if (!row.text(column).isEmpty()) all.computeIfAbsent(row.whole("message_row_id"), _ -> new ArrayList<>()).add(row.text(column));
        });
        return all;
    }

    /** One message and its rows in the other tables. */
    private record Whole(long id, Row row, Row media, String chat, boolean group, long ts, int type) {
        String key() { return row.text("key_id"); }

        boolean fromMe() { return row.yes("from_me"); }

        Long sender() { return row.number("sender_jid_row_id"); }
    }

    /** What it implies (an edit or a delete, each a message of its own as WhatsApp sends them) goes to {@code later}: it follows the chat's messages. */
    void tell(String chat, long id, List<JsonObject> later) throws IOException {
        var row = message.find(id);
        var ts = row.whole("timestamp") > 0 ? row.whole("timestamp") : row.whole("received_timestamp");
        var one = new Whole(id, row, media.find(id), chat, chat.endsWith("@g.us"), ts, (int) row.whole("message_type"));
        var called = call.find(id);
        var log = called == null ? null : called.number("call_log_row_id");
        if (ts <= 0 || one.key().isEmpty()) {
            backup.count("skippedNoTimeOrId");
        } else if (log != null || one.type == 90) {
            var entry = backup.call(log);
            if (entry != null && !entry.used) {
                call(chat, entry);
                return;
            }
            var data = base(one, one.key(), one.fromMe(), one.sender(), ts, "call", "call (the backup keeps no details of it)", null);
            backup.emit("message", data);
            backup.count("callsWithoutDetails");
        } else if (one.type == 7 || system.find(id) instanceof Row line && line.number("action_type") != null) {
            backup.count("skippedSystem");
        } else if (one.type == 15 || one.type == 64) {
            backup.emit("message", base(one, one.key(), one.fromMe(), one.sender(), ts, "text", "", new JsonObject()));
            backup.count("deleted");
            later.add(revoke(one));
        } else {
            told(one, later);
        }
    }

    private void told(Whole one, List<JsonObject> later) throws IOException {
        var kind = options.containsKey(one.id) || List.of(4, 14, 5, 16).contains(one.type) ? "" : kind(one);
        var body = body(one, kind);
        if (body == null) {
            backup.count("skippedType" + one.type);
            return;
        }
        var text = text(body);
        var data = base(one, one.key(), one.fromMe(), one.sender(), one.ts, "text", text, body);
        if (!kind.isEmpty()) {
            data.addProperty("type", "media");
            data.add("media", block(one, kind));
        } else if (body.has("pollCreationMessage")) {
            data.addProperty("type", "poll");
        } else if (body.has("contactMessage") || body.has("contactsArrayMessage") || body.has("locationMessage")) {
            data.addProperty("type", "media");
        }
        if (one.row.yes("starred")) data.addProperty("starred", true);
        if (one.type == 42 || one.type == 43 || one.type == 82) data.addProperty("viewOnce", true);
        backup.emit("message", data);
        backup.count("messages");
        var edit = edited.find(one.id);
        if (edit == null || edit.whole("edited_timestamp") <= 0 || text.isEmpty()) return;
        // the backup holds the text as it reads now, so the message carries it and this marks it edited
        var at = Math.max(edit.whole("edited_timestamp"), one.ts);
        later.add(base(one, EDITED + one.key(), one.fromMe(), one.sender(), at, "text", "", object("protocolMessage", object("key", key(one), "type", "MESSAGE_EDIT",
                "editedMessage", object("conversation", text), "timestampMS", String.valueOf(at)))));
        backup.count("edited");
    }

    private JsonObject base(Whole one, String id, boolean fromMe, Long sender, long ts, String type, String text, JsonObject body) {
        return base(one.chat, one.group, id, fromMe, sender, ts, type, text, body);
    }

    private JsonObject base(String chat, boolean group, String id, boolean fromMe, Long sender, long ts, String type, String text, JsonObject body) {
        var data = object("source", "import", "chat", chat, "fromMe", fromMe, "isGroup", group, "id", id, "ts", ts / 1000, "pushName", "", "sender", sender(chat, group, fromMe, sender), "type", type, "text", text, "body", body);
        // the phone number beside a group member's address, when that is a linked-device id
        if (group && !fromMe && sender != null) putIf(data, "senderPn", names.phone(sender));
        return data;
    }

    /** Who wrote it, as the live connector names them: a group member by the address the group uses. */
    private String sender(String chat, boolean group, boolean fromMe, Long sender) {
        return fromMe ? own : !group ? chat : sender == null ? "" : names.jid(sender);
    }

    private JsonObject key(Whole one) { return key(one.chat, one.group, one.fromMe(), one.key(), one.sender()); }

    private JsonObject key(String chat, boolean group, boolean fromMe, String id, Long sender) {
        var key = object("remoteJID", chat, "fromMe", fromMe, "ID", id);
        if (group) putIf(key, "participant", sender(chat, true, fromMe, sender));
        return key;
    }

    /** A message deleted for everyone, by its sender or by a group admin. */
    private JsonObject revoke(Whole one) throws IOException {
        var how = revoked.find(one.id);
        var admin = how == null ? null : how.number("admin_jid_row_id");
        // a delete is never older than its message; the app reads a chat's changes from its oldest message on
        var at = Math.max(one.ts, how == null ? 0 : how.whole("revoke_timestamp"));
        return base(one, DELETED + one.key(), admin == null && one.fromMe(), admin == null ? one.sender() : admin, at, "text", "", object("protocolMessage", object("key", key(one), "type", "REVOKE")));
    }

    JsonObject reaction(String chat, Reaction one) {
        var group = chat.endsWith("@g.us");
        return base(chat, group, one.key(), one.fromMe(), known(one.sender()), one.ts(), "reaction", one.emoji(), object("reactionMessage", object(
                "key", key(chat, group, one.targetFromMe(), one.target(), known(one.targetSender())), "text", one.emoji(), "senderTimestampMS", String.valueOf(one.sentTs() > 0 ? one.sentTs() : one.ts()))));
    }

    private static Long known(Long sender) { return sender == null || sender <= 0 ? null : sender; }

    /** With its call-log entry a call becomes the rows a live call leaves (offer, accept, terminate), which the app folds into one. */
    void call(String chat, Call call) {
        call.used = true;
        call(chat, call, "offer", (call.video ? "video" : "audio") + " call offer", call.ts);
        if (call.seconds > 0) call(chat, call, "accept", "call accept", call.ts);
        call(chat, call, "terminate", "call terminate", call.ts + Math.max(0, call.seconds) * 1000);
        backup.count("calls");
    }

    private void call(String chat, Call call, String state, String text, long ts) {
        backup.emit("message", object("source", "import", "chat", chat, "fromMe", call.fromMe, "isGroup", call.group, "sender", call.fromMe ? own : chat, "id", "call-" + call.id + "-" + state, "ts", ts / 1000,
                "pushName", "", "type", "call", "text", text, "call", object("callId", call.id, "state", state)));
    }

    private JsonObject body(Whole one, String kind) throws IOException {
        var context = context(one);
        var text = one.row.text("text_data");
        if (options.get(one.id) instanceof List<String> all) {
            var poll = object("name", text, "contextInfo", context);
            var list = new JsonArray();
            all.forEach(each -> list.add(object("optionName", each)));
            poll.add("options", list);
            return object("pollCreationMessage", poll);
        }
        if (one.type == 4 || one.type == 14) return card(text, cards.getOrDefault(one.id, List.of()), context);
        if (one.type == 5 || one.type == 16) {
            var place = location.find(one.id);
            return object("locationMessage", place == null ? object("degreesLatitude", 0, "degreesLongitude", 0, "contextInfo", context)
                    : object("degreesLatitude", place.real("latitude"), "degreesLongitude", place.real("longitude"), "name", some(place.text("place_name")), "address", some(place.text("place_address")), "contextInfo", context));
        }
        if (!kind.isEmpty()) return file(one, kind, first(one.media == null ? "" : one.media.text("media_caption"), text), context);
        if (text.isEmpty()) return null;
        return context == null ? object("conversation", text) : object("extendedTextMessage", object("text", text, "contextInfo", context));
    }

    private static JsonObject card(String name, List<String> cards, JsonObject context) {
        if (cards.size() <= 1) return object("contactMessage", object("displayName", some(name), "vcard", cards.isEmpty() ? null : cards.getFirst(), "contextInfo", context));
        var list = new JsonArray();
        cards.forEach(each -> list.add(object("vcard", each)));
        var all = object("displayName", some(name), "contextInfo", context);
        all.add("contacts", list);
        return object("contactsArrayMessage", all);
    }

    /** The quote of a reply and the forwarded mark, as WhatsApp carries them. */
    private JsonObject context(Whole one) throws IOException {
        JsonObject context = null;
        var quote = quoted.find(one.id);
        if (quote != null && !quote.text("key_id").isEmpty()) {
            var who = quote.yes("from_me") ? own : quote.number("sender_jid_row_id") != null ? names.jid(quote.whole("sender_jid_row_id")) : one.group ? "" : one.chat;
            context = object("stanzaID", quote.text("key_id"), "participant", some(who), "quotedMessage", quote((int) quote.whole("message_type"), some(quote.text("text_data"))));
        }
        var forward = forwarded.find(one.id);
        if (forward != null && forward.number("forward_score") != null) {
            if (context == null) context = new JsonObject();
            context.addProperty("isForwarded", true);
            context.addProperty("forwardingScore", Math.max(1, forward.whole("forward_score")));
        }
        return context;
    }

    private static JsonObject quote(int type, String text) {
        return switch (type) {
            case 1, 42 -> object("imageMessage", object("caption", text));
            case 3, 13, 43 -> object("videoMessage", object("caption", text));
            case 2 -> object("audioMessage", new JsonObject());
            case 9 -> object("documentMessage", object("caption", text));
            case 20 -> object("stickerMessage", new JsonObject());
            case 4 -> object("contactMessage", object("displayName", text));
            case 5 -> object("locationMessage", new JsonObject());
            default -> object("conversation", text);
        };
    }

    /** From Android's message type, or from the mime type for a type this does not know that still carries an attachment. */
    private static String kind(Whole one) {
        var mime = one.media == null ? "" : one.media.text("mime_type");
        return switch (one.type) {
            case 1, 42 -> "image";
            case 2, 82 -> "audio";
            case 3, 13, 43 -> "video";
            case 9 -> "document";
            case 20 -> "sticker";
            default -> one.media == null ? "" : Stream.of("image", "video", "audio").filter(each -> mime.startsWith(each + "/")).findFirst().orElse("document");
        };
    }

    private static String mime(Whole one, String kind) { return first(one.media == null ? "" : one.media.text("mime_type"), MIME.get(kind)); }

    private static long size(Whole one) { return one.media == null ? 0 : Math.max(0, Math.max(one.media.whole("file_size"), one.media.whole("file_length"))); }

    private static long seconds(Whole one) { return one.media == null ? 0 : Math.max(0, one.media.whole("media_duration")); }

    private static boolean voice(Whole one) { return one.media != null && (one.media.text("file_path").contains("Voice Notes") || one.media.text("mime_type").contains("opus")); }

    private static String name(Whole one) {
        if (one.media == null) return "";
        var path = one.media.text("file_path").replace('\\', '/');
        return first(one.media.text("media_name"), path.substring(path.lastIndexOf('/') + 1));
    }

    private static JsonObject file(Whole one, String kind, String caption, JsonObject context) {
        var file = object("mimetype", mime(one, kind), "fileLength", String.valueOf(size(one)), "contextInfo", context);
        if (!kind.equals("audio") && !kind.equals("sticker")) putIf(file, "caption", caption);
        if (kind.equals("video") || kind.equals("audio")) file.addProperty("seconds", seconds(one));
        switch (kind) {
            case "video" -> file.addProperty("gifPlayback", one.type == 13);
            case "audio" -> file.addProperty("PTT", voice(one));
            case "sticker" -> file.addProperty("isAnimated", one.media != null && one.media.yes("is_animated_sticker"));
            case "document" -> {
                putIf(file, "fileName", name(one));
                putIf(file, "title", name(one));
                file.addProperty("pageCount", one.media == null ? 0 : Math.max(0, one.media.whole("page_count")));
            }
            default -> { }
        }
        return object(kind + "Message", file);
    }

    /** The flat summary the app files an attachment by, with the file in the backup when it is there. One that is not is "expired": nothing can fetch it any more. */
    private JsonObject block(Whole one, String kind) {
        var block = object("kind", kind, "mimetype", mime(one, kind), "size", size(one));
        if (kind.equals("audio") && voice(one)) block.addProperty("voice", true);
        if (seconds(one) > 0) block.addProperty("seconds", seconds(one));
        putIf(block, "filename", name(one));
        var file = one.media == null ? "" : files.find(one.media.text("file_path"));
        putIf(block, "importFrom", file);
        block.addProperty("expired", file.isEmpty());
        backup.count(file.isEmpty() ? "mediaNotInBackup" : "mediaInBackup");
        return block;
    }

    private static String text(JsonObject body) {
        var name = body.keySet().iterator().next();
        return switch (name) {
            case "conversation" -> body.get(name).getAsString();
            case "extendedTextMessage" -> in(body, name, "text");
            case "imageMessage", "videoMessage" -> in(body, name, "caption");
            case "documentMessage" -> first(in(body, name, "caption"), in(body, name, "title"));
            case "pollCreationMessage" -> in(body, name, "name");
            default -> "";
        };
    }

    private static String in(JsonObject body, String message, String field) {
        var found = body.getAsJsonObject(message).get(field);
        return found == null ? "" : found.getAsString();
    }

    private static String first(String one, String other) { return one.isEmpty() ? other : one; }

    private static String some(String text) { return text.isEmpty() ? null : text; }
}
