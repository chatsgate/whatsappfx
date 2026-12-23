package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Called;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.Pairs;
import chatsgate.whatsappfx.daemon.Queries;
import chatsgate.whatsappfx.daemon.Sql;
import chatsgate.whatsappfx.daemon.timeline.Timeline;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * The window's only door to the index and the connector. Everything here blocks, so it runs on {@link #io}, one
 * virtual thread, which also keeps the window's reads in the order they were asked. Limits are applied in Java by
 * {@link Queries} (an SQL LIMIT is answered wrongly by ArcadeDB).
 */
final class ChatData {

    static final int PAGE = 100;

    final Hub hub;
    /** Profile pictures and group icons, loaded lazily for the avatars on screen. */
    final Pictures pictures;
    final ExecutorService io = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("wa-chat-io").factory());
    /** The chat list's last lines, the row asked for last first, apart from {@link #io}: scrolling a long list asks for hundreds, which must neither delay opening a chat nor draw the rows now on screen last. */
    final ExecutorService snippets = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingDeque<Runnable>() {
        @Override public boolean offer(Runnable r) { return offerFirst(r); }
    }, Thread.ofVirtual().name("wa-chat-lines").factory());

    ChatData(Hub hub) {
        this.hub = hub;
        this.pictures = new Pictures(hub);
    }

    List<ChatRow> chats() {
        var out = new ArrayList<ChatRow>();
        // every chat: the list draws only the rows on screen, and a search must find the old ones too (an imported archive holds tens of thousands)
        var rows = Queries.chats(hub.index.db(), hub.account, null, Sql.NO_CAP);
        // a group stored without its subject is asked for once; WhatsApp is the only one who knows it
        People.learnGroups(hub, rows.stream().filter(c -> str(c.get("jid")) != null && str(c.get("jid")).endsWith("@g.us")
                && (str(c.get("name")) == null || str(c.get("name")).isBlank())).map(c -> str(c.get("jid"))).toList());
        var lists = hub.lists.all();
        for (var c : rows) {
            var jid = str(c.get("jid"));
            if (jid == null || jid.equals("status@broadcast")) continue;
            var pn = str(c.get("pn"));
            var group = Boolean.TRUE.equals(c.get("isGroup")) || jid.endsWith("@g.us");
            var name = str(c.get("name"));
            var labels = str(c.get("labels"));
            var alias = labels == null ? name : name + "\n" + labels;
            if (group) { if (name == null || name.isBlank()) name = People.group(jid); }
            else {
                // like a phone: the address book first, then WhatsApp's name for them (saved, or "~their own")
                var book = People.addressBook(pn, jid);
                if (book != null) name = book;
            }
            var phone = group || pn == null && jid.endsWith("@lid") ? null : digits(pn != null ? pn : jid);
            var row = new ChatRow(jid, label(name, pn, jid, group), alias, phone,
                    group, num(c.get("lastMsgTs")), num(c.get("unread")));
            row.jids = Pairs.both(hub.index.db(), hub.account, jid);
            row.labels = labels;
            row.pinned = num(c.get("pinned"));
            row.marked = Boolean.TRUE.equals(c.get("markedUnread"));
            row.archived = Boolean.TRUE.equals(c.get("archived"));
            row.lists = lists.stream().filter(l -> row.jids.stream().anyMatch(l.chats()::contains)).map(l -> l.name()).toList();
            out.add(row);
        }
        return pinnedFirst(out);
    }

    /** Pinned chats on top, the latest pinned first; the rest keep their order (newest activity). */
    static List<ChatRow> pinnedFirst(List<ChatRow> rows) {
        rows.sort(java.util.Comparator.comparingLong((ChatRow r) -> r.pinned).reversed());
        return rows;
    }

    /** The newest {@link #PAGE} messages (or a few more, never part of a second) before {@code before} (null: the newest of all), oldest first, merged as a person sees them. */
    List<Msg> messages(String jid, Long before) {
        var raw = Queries.page(hub.index.db(), hub.account, jid, before, PAGE);
        var rows = Timeline.view(hub, jid, raw);
        return MsgBuilder.build(hub, jid, rows, Timeline.lines(hub.index.db(), hub.journal, hub.account, jid, rows));
    }

    /**
     * The file of an attachment, for Open: here already, or fetched through the connector into the Folder of Settings, Attachments
     * (whatever size, because someone clicked it) and waited for. Blocks: run on {@link #io}. Throws when WhatsApp no longer has it.
     */
    java.nio.file.Path fileOf(Pic p) throws Exception {
        if (p.file() != null && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(p.file()))) return java.nio.file.Path.of(p.file());
        var key = chatsgate.whatsappfx.core.model.WaMessage.keyOf(hub.account, p.chat(), p.id());
        var q = datapotter.arcadedbhelper.Query.query(hub.index.db(), chatsgate.whatsappfx.core.model.WaMessage.TYPEDEF);
        var row = q.eq(chatsgate.whatsappfx.core.model.WaMessage.$key, key).firstOrNull();
        if (row != null && "done".equals(row.mediaState()) && row.localPath() != null && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(row.localPath())))
            return java.nio.file.Path.of(row.localPath());
        var started = hub.media.fetch(p.chat(), p.id());
        if (!"queued".equals(started)) throw new IllegalStateException(started);
        for (var i = 0; i < 360; i++) {
            Thread.sleep(500);
            row = datapotter.arcadedbhelper.Query.query(hub.index.db(), chatsgate.whatsappfx.core.model.WaMessage.TYPEDEF)
                    .eq(chatsgate.whatsappfx.core.model.WaMessage.$key, key).firstOrNull();
            var state = row == null ? null : row.mediaState();
            if ("done".equals(state) && row.localPath() != null) return java.nio.file.Path.of(row.localPath());
            if ("expired".equals(state)) throw new PicGone();
            if ("failed".equals(state) || "toolarge".equals(state)) throw new IllegalStateException("could not be downloaded (" + state + ")");
        }
        throw new IllegalStateException("still downloading; try again in a moment");
    }

    /** The newest line that has something to show, for the chat list, as the chat shows it (a reaction is no line of its own). */
    String snippet(String jid) {
        for (var m : Timeline.view(hub, jid, Queries.messages(hub.index.db(), hub.account, jid, null, null, 12))) {
            if (Boolean.TRUE.equals(m.get("deleted"))) return "🚫 " + ("me".equals(m.get("deletedBy")) ? MsgBuilder.DELETED_MINE : MsgBuilder.DELETED);
            if (m.get("call") != null) return "📞 " + str(m.get("text"));
            var text = body(m);
            if (text != null) People.learn(hub, java.util.List.of(), java.util.List.of(text), java.util.Map.of());
            if (text != null) return (Boolean.TRUE.equals(m.get("fromMe")) ? "You: " : "") + chatsgate.whatsappfx.ui.format.WhatsappFormat.oneLine(People.mentions(text));
        }
        return "";
    }

    /** Through the connector, as {@code whatsappcli send} does; the connector echoes the sent message into the index. */
    void send(String jid, String text) throws Exception {
        hub.app.allow("write");
        var reply = hub.connector.call("send.text", Map.of("chat", jid, "text", text), 120);
        if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
        chatsgate.whatsappfx.ui.Sound.play("message-sent");
    }

    /** A file to a chat, as {@code whatsappcli send --file} does: an image as an image, anything else as a document (a picture too big to go as one goes as a document). */
    void sendFile(String jid, java.nio.file.Path file, String caption) throws Exception {
        hub.app.allow("send file");
        var as = Attach.isImage(file) ? "image" : "document";
        try {
            chatsgate.whatsappfx.daemon.Writes.sendMedia(hub, jid, file.toString(), caption, as, null, null, null);
        } catch (Exception e) {
            if (!"image".equals(as) || !String.valueOf(e.getMessage()).contains("document")) throw e;
            chatsgate.whatsappfx.daemon.Writes.sendMedia(hub, jid, file.toString(), caption, "document", null, null, null);
        }
    }

    /** A voice message (PRP 0017): the recording as WhatsApp's push-to-talk audio with its length and bars; a reply when {@code quoteId} is given. */
    void sendVoice(String jid, chatsgate.whatsappfx.ui.voice.VoiceNote note, String quoteId) throws Exception {
        hub.app.allow("send voice message");
        chatsgate.whatsappfx.daemon.Writes.sendVoice(hub, jid, note.file().toString(), note.seconds(), note.waveform(), quoteId);
        chatsgate.whatsappfx.ui.Sound.play("message-sent");
    }

    /** A reply quoting message {@code id}, as {@code whatsappcli reply} sends it. */
    void reply(String jid, String id, String text) throws Exception {
        hub.app.allow("write");
        chatsgate.whatsappfx.daemon.Writes.reply(hub, jid, id, text, null);
    }

    /** New text for one of our own messages. */
    void edit(String jid, String id, String text) throws Exception {
        hub.app.allow("write");
        chatsgate.whatsappfx.daemon.Writes.edit(hub, jid, id, text);
    }

    /** A reaction; an empty emoji takes it away. */
    void react(String jid, String id, String emoji) throws Exception {
        hub.app.allow("write");
        chatsgate.whatsappfx.daemon.Writes.react(hub, jid, id, emoji, null, null);
    }

    void star(String jid, String id, boolean on) throws Exception {
        hub.app.allow("write");
        chatsgate.whatsappfx.daemon.Writes.star(hub, jid, id, on, null, null);
    }

    /** Deletes one of our own messages for everyone, as {@code whatsappcli delete} does; WhatsApp's refusal comes back as the error. */
    void delete(String jid, String id) throws Exception {
        hub.app.allow("write");
        chatsgate.whatsappfx.daemon.Writes.delete(hub, jid, id);
    }

    void close() {
        io.shutdownNow();
        snippets.shutdownNow();
        pictures.close();
    }

    static String body(Map<String, Object> m) {
        var text = str(m.get("text"));
        if (text != null && !text.isBlank()) return text;
        var kind = str(m.get("mediaKind"));
        if (kind == null) return null;
        var file = str(m.get("filename"));
        return "📎 " + kind + (file == null ? "" : "  " + file);
    }

    static String label(String name, String pn, String jid, boolean group) {
        if (name != null && !name.isBlank()) return name;
        if (group) return "Group " + digits(jid);
        // a hidden id is not a number, however much it looks like one
        return pn == null && jid.endsWith("@lid") ? Called.UNKNOWN : "+" + digits(pn != null ? pn : jid);
    }

    static String digits(String jid) {
        if (jid == null) return null;
        var at = jid.indexOf('@');
        var local = at < 0 ? jid : jid.substring(0, at);
        var colon = local.indexOf(':');
        return colon < 0 ? local : local.substring(0, colon);
    }

    static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    static long num(Object v) {
        return v instanceof Number n ? n.longValue() : 0;
    }
}
