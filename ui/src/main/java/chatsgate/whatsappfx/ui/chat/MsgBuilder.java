package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.timeline.Bodies;
import chatsgate.whatsappfx.daemon.timeline.Quote;
import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.obj;

/**
 * The merged rows of a page (daemon Timeline) and their journal lines made into what the window draws: names resolved first in one
 * connector call (senders, quoted senders, @mentions), a deleted message as WhatsApp words it, a picture's thumbnail out of its line.
 */
final class MsgBuilder {

    static final String DELETED = "This message was deleted", DELETED_MINE = "You deleted this message";

    private MsgBuilder() {}

    /** Oldest first. */
    static List<Msg> build(Hub hub, String jid, List<Map<String, Object>> rows, Map<String, JsonObject> lines) {
        learnNames(hub, jid, rows, lines);
        var own = hub.ownUser();
        var out = new ArrayList<Msg>();
        for (var m : rows) {
            var msg = one(hub, jid, m, lines.get(str(m.get("id"))), own);
            if (msg != null) out.add(msg);
        }
        Collections.reverse(out);
        return out;
    }

    static void learnNames(Hub hub, String jid, List<Map<String, Object>> rows, Map<String, JsonObject> lines) {
        var group = jid.endsWith("@g.us");
        var senders = new ArrayList<String>();
        var texts = new ArrayList<String>();
        var pushNames = new HashMap<String, String>();
        for (var m : rows) {
            var sender = str(m.get("sender"));
            if (group && sender != null && !Boolean.TRUE.equals(m.get("fromMe"))) senders.add(sender);
            if (sender != null && str(m.get("pushName")) != null) pushNames.putIfAbsent(sender, str(m.get("pushName")));
            texts.add(str(m.get("text")));
            var q = quote(lines.get(str(m.get("id"))));
            if (q != null && q.sender() != null) senders.add(q.sender());
        }
        People.learn(hub, senders, texts, pushNames);
    }

    static Msg one(Hub hub, String jid, Map<String, Object> m, JsonObject line, String own) {
        var call = m.get("call") instanceof Map<?, ?> c ? new CallView().media(str(c.get("media"))).outcome(str(c.get("outcome")))
                .direction(str(c.get("direction"))).audio(str(c.get("audio"))).transcript(str(c.get("transcript"))) : null;
        var deleted = Boolean.TRUE.equals(m.get("deleted"));
        var pic = call != null || deleted ? null : pic(m.get("chat") == null ? jid : str(m.get("chat")), m, line);
        String text;
        if (call != null) text = str(m.get("text"));
        else if (deleted) text = "me".equals(m.get("deletedBy")) ? DELETED_MINE : DELETED;
        else text = pic != null ? (str(m.get("text")) == null ? "" : str(m.get("text"))) : ChatData.body(m);
        if (text == null) return null;
        var sender = str(m.get("sender"));
        var who = People.name(sender);
        var msg = new Msg().id(str(m.get("id"))).fromMe(Boolean.TRUE.equals(m.get("fromMe"))).ts(num(m.get("ts")))
                .who(who != null ? who : str(m.get("pushName"))).sender(sender).text(call != null || deleted ? text : People.mentions(text))
                .starred(Boolean.TRUE.equals(m.get("starred"))).pic(pic).call(call).deleted(deleted).deletedBy(str(m.get("deletedBy")))
                .edited(Boolean.TRUE.equals(m.get("edited")));
        if (m.get("reactions") instanceof List<?> list)
            for (var x : list) if (x instanceof Map<?, ?> r) {
                msg.reactions().add(str(r.get("emoji")));
                if (Boolean.TRUE.equals(r.get("fromMe"))) msg.myReaction(str(r.get("emoji")));
            }
        if (!deleted && call == null) {
            var q = quote(line);
            if (q != null) msg.quoteId(q.id()).quoteKind(q.kind()).quoteWho(quoteWho(q, jid, own))
                    .quoteText(q.text() == null ? null : People.mentions(q.text()));
            msg.forwarded(Bodies.forwarded(obj(line, "body")));
            msg.albumId(Albums.idOf(obj(line, "body")));
        }
        return msg;
    }

    static Quote quote(JsonObject line) {
        return line == null ? null : Bodies.quote(obj(line, "body"));
    }

    /** "You", the sender's name, or in a one-to-one chat with no participant named the other person. */
    static String quoteWho(Quote q, String jid, String own) {
        var sender = q.sender();
        if (sender == null || sender.isBlank()) sender = jid.endsWith("@g.us") ? null : jid;
        if (sender == null) return "";
        if (own != null && own.equals(People.digits(sender))) return "You";
        var name = People.name(sender);
        return name != null && !name.isBlank() ? name : People.number(sender);
    }

    /**
     * What an attachment shows: its thumbnail out of the journal line (inside the message, nothing to download), and the file when
     * it is on this machine: the filed copy, or for a message we sent the very file we sent from. Every attachment gets one.
     */
    static Pic pic(String jid, Map<String, Object> m, JsonObject line) {
        var kind = str(m.get("mediaKind"));
        if (kind == null) return null;
        var id = str(m.get("id"));
        String file = null;
        var path = str(m.get("localPath"));
        if (path != null && "done".equals(str(m.get("mediaState"))) && Files.isRegularFile(Path.of(path))) file = path;
        String thumb = null;
        int w = 0, h = 0;
        try {
            if (line != null) {
                var sentFrom = obj(line, "media") != null && obj(line, "media").has("sentFrom") ? obj(line, "media").get("sentFrom").getAsString() : null;
                if (file == null && sentFrom != null && Files.isRegularFile(Path.of(sentFrom))) file = sentFrom;
                var inner = obj(obj(line, "body"), kind + "Message");
                if (inner != null) {
                    if (inner.has("JPEGThumbnail")) thumb = inner.get("JPEGThumbnail").getAsString();
                    if (inner.has("width")) w = inner.get("width").getAsInt();
                    if (inner.has("height")) h = inner.get("height").getAsInt();
                }
            }
        } catch (Exception e) {
            Log.warn("no thumbnail for " + id + ": " + e.getMessage());
        }
        var state = file != null ? null : str(m.get("mediaState"));
        if (state != null && !state.equals("expired") && !state.equals("failed") && !state.equals("toolarge")) state = null;
        return new Pic().kind(kind).thumb64(thumb).file(file).w(w).h(h).name(str(m.get("filename"))).size(num(m.get("size"))).chat(jid).id(id).state(state);
    }

    static String str(Object v) { return v == null ? null : String.valueOf(v); }

    static long num(Object v) { return v instanceof Number n ? n.longValue() : 0; }
}
