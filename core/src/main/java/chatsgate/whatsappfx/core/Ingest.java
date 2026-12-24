package chatsgate.whatsappfx.core;

import com.arcadedb.database.Database;
import com.google.gson.JsonObject;
import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaContact;
import chatsgate.whatsappfx.core.model.WaMessage;
import chatsgate.whatsappfx.wire.DaemonClient;
import datapotter.arcadedbhelper.Upsert;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static chatsgate.whatsappfx.core.Json.bool;
import static chatsgate.whatsappfx.core.Json.num;
import static chatsgate.whatsappfx.core.Json.str;
import static chatsgate.whatsappfx.core.model.WaChat.$key;
import static datapotter.arcadedbhelper.Query.query;
import static datapotter.arcadedbhelper.Upsert.upsert;

/** Turns connector events into a journal line and an index row, in that order. */
public final class Ingest {

    private final String account;
    private final Journal journal;
    private final Database db;

    public Ingest(String account, Journal journal, Database db) {
        this.account = account;
        this.journal = journal;
        this.db = db;
    }

    /**
     * A message already in the journal is not written to it twice.
     *
     * <p>The index has always been idempotent, keyed on the message, but the journal appended
     * unconditionally — and WhatsApp replays the entire history on every re-pair. Left alone, each
     * relogin wrote a second copy of every message this account has ever received, so the truth-store
     * grew by its whole size each time somebody recovered a banned device. The existing row already
     * carries the offset of the line, so the honest answer is to reuse it.</p>
     */
    /** True when the message is new here (written to the journal now); false for one already stored, as WhatsApp sends again after a connector restart. */
    public boolean message(JsonObject data) {
        var chat = str(data, "chat");
        var msgId = str(data, "id");
        if (chat == null || msgId == null) return false;
        var known = existing(WaMessage.keyOf(account, chat, msgId));
        var offset = known == null ? null : known.joff();
        // only a group key was stored under this id, and here is the message itself: it is new, and belongs in the journal
        var fresh = offset == null || !keyOnly(data) && wordless(known) && keyOnly(chat, offset);
        if (fresh) {
            try {
                offset = journal.append(chat, DaemonClient.GSON.toJson(data));
            } catch (Exception e) {
                Log.error("journal append failed for " + chat, e);
                return false;
            }
        }
        indexRowRetrying(data, offset);
        return fresh;
    }

    /**
     * A group message that carries nothing but the sender's group key. WhatsApp sends the key with a person's first message after it
     * changed, and whatsmeow reports the two as two messages with the same id, the key first.
     */
    public static boolean keyOnly(JsonObject data) {
        if (!data.has("body") || !data.get("body").isJsonObject()) return false;
        var body = data.getAsJsonObject("body");
        return body.has("senderKeyDistributionMessage") && body.size() == (body.has("messageContextInfo") ? 2 : 1);
    }

    private boolean keyOnly(String chat, long offset) {
        try {
            var line = journal.lineAt(chat, offset);
            return line != null && line.contains("senderKeyDistributionMessage") && keyOnly(DaemonClient.GSON.fromJson(line, JsonObject.class));
        } catch (Exception e) {
            Log.warn("journal line not read: " + e.getMessage());
            return false;
        }
    }

    private static boolean wordless(WaMessage m) {
        return (m.text() == null || m.text().isBlank()) && m.mediaKind() == null;
    }

    /**
     * For journals written before {@link #message} knew about keys (up to 0.3.11): the line at {@code offset} is only a key, while the
     * index holds what the message said. Writes that into the journal, so a rebuild finds it. A file's own key is lost with the body.
     * False when there is nothing to save, or the message has a line of its own.
     */
    public boolean rescue(JsonObject keyLine, long offset) {
        var chat = str(keyLine, "chat");
        var id = str(keyLine, "id");
        if (chat == null || id == null) return false;
        var row = existing(WaMessage.keyOf(account, chat, id));
        if (row == null || wordless(row) || row.joff() == null || row.joff() != offset) return false;
        var line = keyLine.deepCopy();
        line.remove("body");
        line.addProperty("type", row.type());
        if (row.text() != null) {
            line.addProperty("text", row.text());
            if (row.mediaKind() == null) {
                var body = new JsonObject();
                body.addProperty("conversation", row.text());
                line.add("body", body);
            }
        }
        if (row.mediaKind() != null) {
            var media = new JsonObject();
            media.addProperty("kind", row.mediaKind());
            media.addProperty("mimetype", row.mimetype());
            if (row.filename() != null) media.addProperty("filename", row.filename());
            if (row.size() != null) media.addProperty("size", row.size());
            line.add("media", media);
        }
        line.addProperty("rescued", true);
        try {
            indexRowRetrying(line, journal.append(chat, DaemonClient.GSON.toJson(line)));
            return true;
        } catch (IOException e) {
            Log.warn("message not saved into the journal: " + e.getMessage());
            return false;
        }
    }

    /** How often the index row is written before giving up: ArcadeDB's own transaction retries 3 times, which was not always enough. */
    static final int INDEX_TRIES = 8;

    /**
     * The index row, written again when ArcadeDB asks for a retry. Two numbers in one group get the same message at the same moment and
     * both write the one shared index; on 2026-12-10 four tries in a row collided and the message was in one number's journal but
     * missing from its chat window. The row is an upsert by key, so writing it again is safe; a random pause stops the two writers
     * from meeting again in step.
     */
    private void indexRowRetrying(JsonObject data, long offset) {
        for (int i = 1; ; i++) {
            try {
                indexRow(data, offset);
                return;
            } catch (com.arcadedb.exception.NeedRetryException e) {
                if (i >= INDEX_TRIES) throw e;
                try {
                    Thread.sleep(java.util.concurrent.ThreadLocalRandom.current().nextLong(10, 40L * i));
                } catch (InterruptedException x) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    /**
     * The index half alone, for a rebuild: the line is already in the journal at {@code offset}, so
     * appending it again would duplicate the truth in the name of restoring a view of it.
     */
    public boolean indexRow(JsonObject data, long offset) {
        var chat = str(data, "chat");
        var msgId = str(data, "id");
        if (chat == null || msgId == null) return false;
        var media = data.has("media") && data.get("media").isJsonObject() ? data.getAsJsonObject("media") : null;
        var key = WaMessage.keyOf(account, chat, msgId);
        // a key says nothing about a message already here: a rebuild must not empty it
        if (keyOnly(data) && existing(key) != null) return true;
        // The same message arrives again on every reconnect that replays history. Writing the initial
        // attachment state unconditionally would walk a filed attachment back to unfetched and offer it
        // to the next backfill as work.
        var settled = media == null ? null : settledState(key);
        db.transaction(() -> {
            var u = upsert(db, WaMessage.TYPEDEF).key(WaMessage.$key, key)
                    .set(WaMessage.$account, account)
                    .set(WaMessage.$chat, chat)
                    .set(WaMessage.$msgId, msgId)
                    .set(WaMessage.$sender, str(data, "sender"))
                    .set(WaMessage.$senderPn, str(data, "senderPn"))
                    .set(WaMessage.$chatPn, str(data, "chatPn"))
                    .set(WaMessage.$fromMe, bool(data, "fromMe"))
                    .set(WaMessage.$isGroup, bool(data, "isGroup"))
                    .set(WaMessage.$ts, num(data, "ts"))
                    .set(WaMessage.$pushName, str(data, "pushName"))
                    .set(WaMessage.$type, typeOf(data))
                    .set(WaMessage.$text, str(data, "text"))
                    .set(WaMessage.$source, str(data, "source"))
                    .set(WaMessage.$joff, offset);
            if (media != null) {
                u.set(WaMessage.$mediaKind, str(media, "kind"))
                        .set(WaMessage.$mimetype, str(media, "mimetype"))
                        .set(WaMessage.$filename, str(media, "filename"))
                        .set(WaMessage.$size, num(media, "size"))
                        // "none", not "queued": policy decides separately whether this is ever fetched,
                        // and calling every attachment queued made 646 rows nobody had queued read as
                        // pending work.
                        .set(WaMessage.$mediaState, settled != null ? settled
                                : Boolean.TRUE.equals(bool(media, "expired")) ? "expired" : "none");
            }
            callAudio(u, data);
            // a backup knows what the account starred; live messages never say, and leave the field alone
            if (Boolean.TRUE.equals(bool(data, "starred"))) u.set(WaMessage.$starred, true);
            u.save();
        });
        return true;
    }

    /**
     * A call recorded on this PC is a call row whose {@code call.audio} names the file: indexed as an audio attachment already filed,
     * so the chat window opens it like any other, and as "deleted" once the file is gone (the privacy deletion keeps the transcript).
     */
    private static void callAudio(Upsert<WaMessage> u, JsonObject data) {
        var call = data.has("call") && data.get("call").isJsonObject() ? data.getAsJsonObject("call") : null;
        var audio = call == null ? null : str(call, "audio");
        if (audio == null) return;
        var there = Files.isRegularFile(Path.of(audio));
        u.set(WaMessage.$mediaKind, there ? "audio" : null)
                .set(WaMessage.$mimetype, str(call, "audioType"))
                .set(WaMessage.$filename, Path.of(audio).getFileName().toString())
                .set(WaMessage.$mediaState, there ? "done" : "deleted")
                .set(WaMessage.$localPath, there ? audio : null);
    }

    /**
     * Protocol traffic named as such. whatsmeow reports app-state key shares, peer-data operations and
     * sender-key distribution with {@code Type == "text"}, which put nine rows of encryption
     * housekeeping into the self chat looking exactly like nine text messages with nothing in them.
     * They stay recorded — they are real events and the journal keeps everything — but an agent asking
     * what is in a chat can now tell them apart from something a person said.
     */
    private static String typeOf(JsonObject data) {
        var declared = str(data, "type");
        var text = str(data, "text");
        if (text != null && !text.isBlank()) return declared;
        var body = data.has("body") && data.get("body").isJsonObject() ? data.getAsJsonObject("body") : null;
        if (body == null || body.size() != 1) return declared;
        for (var field : new String[]{"protocolMessage", "senderKeyDistributionMessage",
                "deviceSentMessage", "keepInChatMessage"}) {
            if (body.has(field)) return "protocol";
        }
        return declared;
    }

    /**
     * A state a re-delivery must not undo: the file is on disk, we decided not to take it, or we tried
     * and WhatsApp had dropped it.
     *
     * <p>Expiry belongs here even though it looks like something the message itself reports. The flag
     * in the journal line says whether the media had a direct path at sync time; expiry is what we
     * learned by attempting the download later, so a replay of the line cannot know it. A reindex that
     * dropped it walked three known-expired attachments back to unfetched and offered them to the next
     * backfill as work. An explicit {@code fetch --id} still overrides all of this.
     */
    private String settledState(String key) {
        var row = existing(key);
        var state = row == null ? null : row.mediaState();
        return "done".equals(state) || "toolarge".equals(state) || "expired".equals(state) ? state : null;
    }

    private WaMessage existing(String key) {
        return query(db, WaMessage.TYPEDEF).eq(WaMessage.$key, key).firstOrNull();
    }

    /** Where the journal already holds this message, or null when it does not: a re-run of an import writes nothing twice. */
    public Long offsetOf(String chat, String msgId) {
        var row = existing(WaMessage.keyOf(account, chat, msgId));
        return row == null ? null : row.joff();
    }

    public void chat(JsonObject d) {
        var jid = str(d, "jid");
        if (jid == null) return;
        var key = WaChat.keyOf(account, jid);
        db.transaction(() -> {
            var u = upsert(db, WaChat.TYPEDEF).key($key, key)
                .set(WaChat.$account, account)
                .set(WaChat.$jid, jid)
                .set(WaChat.$isGroup, jid.endsWith("@g.us"))
                .set(WaChat.$endOfHistory, bool(d, "endOfHistory"));
            // older history asked for one chat carries none of its state, and must not erase it
            if (d.has("archived")) u.set(WaChat.$mediaVisibility, str(d, "mediaVisibility"))
                .set(WaChat.$archived, bool(d, "archived"))
                .set(WaChat.$pinned, num(d, "pinned"))
                .set(WaChat.$muteEndTime, num(d, "muteEndTime"))
                .set(WaChat.$unreadCount, num(d, "unreadCount"))
                .set(WaChat.$markedUnread, bool(d, "markedUnread"))
                .set(WaChat.$lastMsgTs, num(d, "lastMsgTs"));
            // A later chunk that carries no name must not erase a name already resolved for this chat.
            setIfPresent(u, WaChat.$name, str(d, "name"));
            setIfPresent(u, WaChat.$labels, str(d, "labels"));
            setIfPresent(u, WaChat.$pn, str(d, "pn"));
            u.save();
        });
    }

    /**
     * A chat muted or unmuted on another device (app state): only the end of the mute changes, in milliseconds as WhatsApp sends
     * it, 0 when unmuted, -1 for always. The history-sync fields of the chat stay as they are.
     */
    public void mute(JsonObject d) {
        var jid = str(d, "jid");
        if (jid == null) return;
        var end = Boolean.TRUE.equals(bool(d, "muted")) ? num(d, "muteEndTime") : Long.valueOf(0);
        db.transaction(() -> upsert(db, WaChat.TYPEDEF).key($key, WaChat.keyOf(account, jid))
                .set(WaChat.$account, account)
                .set(WaChat.$jid, jid)
                .set(WaChat.$isGroup, jid.endsWith("@g.us"))
                .set(WaChat.$muteEndTime, end == null ? -1L : end)
                .save());
    }

    public void contact(JsonObject d) {
        var jid = str(d, "jid");
        if (jid == null) return;
        var key = WaContact.keyOf(account, jid);
        db.transaction(() -> {
            var u = upsert(db, WaContact.TYPEDEF).key(WaContact.$key, key)
                    .set(WaContact.$account, account)
                    .set(WaContact.$jid, jid);
            setIfPresent(u, WaContact.$pushName, str(d, "pushName"));
            setIfPresent(u, WaContact.$fullName, str(d, "fullName"));
            setIfPresent(u, WaContact.$firstName, str(d, "firstName"));
            setIfPresent(u, WaContact.$businessName, str(d, "businessName"));
            u.save();
        });
    }

    /** Names arrive from several sources at different times; a later blank must not erase an earlier name. */
    private static <T extends datapotter.arcadedbhelper.ArcadeDoc_I<T>> void setIfPresent(
            datapotter.arcadedbhelper.Upsert<T> u, datapotter.datahelper.Field<T, String> f, String v) {
        if (v != null && !v.isBlank()) u.set(f, v);
    }
}
