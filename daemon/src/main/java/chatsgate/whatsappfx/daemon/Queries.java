package chatsgate.whatsappfx.daemon;

import com.arcadedb.database.Database;
import chatsgate.whatsappfx.core.Search;
import chatsgate.whatsappfx.core.google.Phones;
import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaMessage;
import datapotter.datahelper.Field_I;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static chatsgate.whatsappfx.daemon.Sql.esc;

/**
 * Every read verb. Free to call and merely audited — this is local data, not a credential.
 *
 * <p>All of it goes through {@link Sql}. The typed builder is not used for any listing: it under-reads
 * whenever a limit meets anything the chosen index does not cover, and it applies {@code orderBy}
 * after that limit, so "newest first" came back neither newest nor complete. See {@link Sql} for the
 * measurements.
 */
public final class Queries {

    private Queries() {}

    /**
     * The columns of a message listing, as fields rather than as strings, so renaming one in the model
     * is a compile error here instead of a column that silently stops being filled in.
     *
     * <p>What each is PRINTED as is not decided here: {@link Columns#printedName} holds the one
     * definition of the presentation names, and {@code query} reads the same table to resolve a
     * printed name back to storage. Two copies of that mapping would drift, and the drift is precisely
     * the fault this arrangement exists to prevent — a reader learns the column name {@code id} from a
     * listing, writes it into SQL, and gets a column of nulls with no error.
     */
    private static final List<Field_I<WaMessage, ?>> MSG_FIELDS = List.of(
            WaMessage.$msgId, WaMessage.$chat, WaMessage.$sender, WaMessage.$senderPn, WaMessage.$fromMe,
            WaMessage.$ts, WaMessage.$pushName, WaMessage.$type, WaMessage.$text, WaMessage.$mediaKind,
            WaMessage.$mimetype, WaMessage.$filename, WaMessage.$size, WaMessage.$mediaState,
            WaMessage.$localPath, WaMessage.$localSha256, WaMessage.$reaction, WaMessage.$starred);

    /**
     * Conversations, most recent first.
     *
     * <p>Recency and counts are derived from the messages rather than read off the chat record: the
     * conversation records history sync sends arrive with a zero timestamp. One pass, kept in memory ({@link ChatTallies}), does the
     * whole job, which also replaces three per-chat queries each — 630 of them on this index.
     *
     * <p>A chat that holds messages but never got a conversation record — the self chat and
     * {@code status@broadcast} are both like this — is listed too. Leaving it out made its messages
     * undiscoverable: nothing named the jid that {@code messages --chat} needs.
     */
    public static List<Map<String, Object>> chats(Database db, String account, String contains, int limit) {
        var a = esc(account);
        var tallies = ChatTallies.of(db).chats(db, account);
        var names = ChatTallies.of(db).names(db, account);
        var wanted = contains == null ? null : Search.of(contains);
        var order = new LinkedHashSet<String>();
        var records = new LinkedHashMap<String, Map<String, Object>>();
        for (var c : Sql.all(db, "select from WaChat where account = '" + a + "'")) {
            var jid = str(c.get("jid"));
            if (jid == null) continue;
            records.put(jid, c);
            order.add(jid);
        }
        order.addAll(tallies.keySet());

        var out = new ArrayList<Map<String, Object>>();
        for (var jid : order) {
            var c = records.get(jid);
            var t = tallies.getOrDefault(jid, new Tally());
            var pn = c == null ? null : str(c.get("pn"));
            // a LID chat whose record has no number: its messages carry it
            if ((pn == null || pn.isBlank()) && jid.endsWith("@lid")) pn = t.pn;
            var name = displayName(c, jid, pn, names);
            var labels = c == null ? null : str(c.get("labels"));
            if (wanted != null && !matches(wanted, jid, name, pn) && !wanted.text(Search.fold(labels))) continue;
            var m = new LinkedHashMap<String, Object>();
            m.put("jid", jid);
            m.put("name", name);
            m.put("labels", labels);
            m.put("pn", pn);
            m.put("isGroup", c == null ? jid.endsWith("@g.us") : c.get("isGroup"));
            m.put("lastMsgTs", t.newest == 0 ? null : t.newest);
            // Through the same table the query verb reads, so this rename cannot become a second,
            // divergent opinion about what a chat listing calls WaChat.unreadCount.
            m.put(Columns.printedName(WaChat.__, WaChat.$unreadCount.name()),
                    c == null ? null : c.get(WaChat.$unreadCount.name()));
            m.put("pinned", c == null ? null : c.get("pinned"));
            m.put("archived", c == null ? null : c.get("archived"));
            m.put("markedUnread", c == null ? null : c.get("markedUnread"));
            m.put("mediaVisibility", c == null ? null : c.get("mediaVisibility"));
            m.put("mediaPolicy", c == null || c.get("mediaPolicy") == null ? "inherit" : c.get("mediaPolicy"));
            m.put("messages", t.messages);
            m.put("attachments", t.attachments);
            m.put("known", c != null);
            out.add(m);
        }
        out.sort((x, y) -> Long.compare(num(y.get("lastMsgTs")), num(x.get("lastMsgTs"))));
        return out.size() <= limit ? out : new ArrayList<>(out.subList(0, limit));
    }

    /** The chat's own name, else whatever the contact list knows under its LID or its phone number. */
    private static String displayName(Map<String, Object> chat, String jid, String pn, Map<String, String> names) {
        if (chat != null) {
            var own = str(chat.get("name"));
            if (own != null && !own.isBlank()) return own;
        }
        for (var key : new String[]{pn, jid}) {
            if (key == null) continue;
            var found = names.get(key);
            if (found != null) return found;
        }
        return null;
    }

    static String best(java.util.function.Function<String, String> field) {
        for (var f : new String[]{"fullName", "businessName", "pushName", "firstName"}) {
            var v = field.apply(f);
            // the name a person gave themselves is shown with a tilde, as WhatsApp does, so it is not mistaken for a saved one
            if (v != null && !v.isBlank()) return f.equals("pushName") ? "~" + v.strip().replaceFirst("^~", "") : v;
        }
        return null;
    }

    public static List<Map<String, Object>> messages(Database db, String account, String chat,
                                                     String contains, Long before, int limit) {
        if (chat == null && contains != null) {
            var needle = contains.toLowerCase(Locale.ROOT);
            return printed(Scan.newest(db, account, before, limit, d -> d.getString("text") != null && d.getString("text").toLowerCase(Locale.ROOT).contains(needle)));
        }
        var sql = new StringBuilder("select from WaMessage where account = '").append(esc(account)).append('\'');
        if (chat != null) sql.append(" and chat = '").append(esc(chat)).append('\'');
        // a bound on ts, even an open one, makes the engine walk the (chat, ts) index in order instead of sorting the whole chat
        if (before != null || chat != null) sql.append(" and ts < ").append(before != null ? before : Long.MAX_VALUE);
        if (contains != null) sql.append(" and text ilike '%").append(esc(contains)).append("%'");
        sql.append(" order by ts desc");
        return rows(db, sql.toString(), limit);
    }

    public static List<Map<String, Object>> media(Database db, String account, String chat, String state, int limit) {
        if (chat == null) return printed(Scan.newest(db, account, null, limit, d -> d.getString("mediaKind") != null && (state == null || state.equals(d.getString("mediaState")))));
        var sql = new StringBuilder("select from WaMessage where account = '")
                .append(esc(account)).append("' and mediaKind is not null");
        if (chat != null) sql.append(" and chat = '").append(esc(chat)).append('\'');
        if (state != null) sql.append(" and mediaState = '").append(esc(state)).append('\'');
        sql.append(" order by ts desc");
        return rows(db, sql.toString(), limit);
    }

    private static List<Map<String, Object>> printed(List<com.arcadedb.database.Document> found) {
        var out = new ArrayList<Map<String, Object>>();
        for (var d : found) {
            var m = new LinkedHashMap<String, Object>();
            for (var f : MSG_FIELDS) m.put(Columns.printedName(WaMessage.__, f.name()), d.get(f.name()));
            out.add(m);
        }
        return out;
    }

    private static List<Map<String, Object>> rows(Database db, String sql, int limit) {
        var out = new ArrayList<Map<String, Object>>();
        for (var r : Sql.query(db, sql, limit)) {
            var m = new LinkedHashMap<String, Object>();
            for (var f : MSG_FIELDS) m.put(Columns.printedName(WaMessage.__, f.name()), r.get(f.name()));
            out.add(m);
        }
        return out;
    }

    public static List<Map<String, Object>> contacts(Database db, String account, String contains, int limit) {
        var out = new ArrayList<Map<String, Object>>();
        var wanted = contains == null ? null : Search.of(contains);
for (var c : Sql.all(db, "select from WaContact where account = '" + esc(account) + "'")) {
            var jid = str(c.get("jid"));
            var name = best(f -> str(c.get(f)));
            if (wanted != null && !matches(wanted, jid, name, null)) continue;
            var m = new LinkedHashMap<String, Object>();
            m.put("jid", jid);
            m.put("name", name == null ? jid : name);
            m.put("pushName", c.get("pushName"));
            out.add(m);
            if (out.size() >= limit) break;
        }
        return out;
    }

    /** Durable attachment tally, straight off the index, so a restart does not report zero filed. */
    public static Map<String, Object> mediaTally(Database db, String account) {
        var m = new LinkedHashMap<String, Object>();
        Scan.each(db, account, d -> {
            if (d.getString("mediaKind") == null) return;
            var state = d.getString("mediaState");
            m.merge(state == null ? "none" : state, 1L, (a, b) -> (Long) a + (Long) b);
        });
        return m;
    }

    /** By name or id, else by the digits of the phone number (a LID is not one). */
    private static boolean matches(Search s, String jid, String name, String pn) {
        var of = pn != null ? pn : jid != null && jid.endsWith("@s.whatsapp.net") ? jid : null;
        return s.text(Search.fold(name)) || s.text(Search.fold(jid)) || s.text(Search.fold(pn)) || s.number(Phones.ofJid(of));
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static long num(Object v) {
        return v instanceof Number n ? n.longValue() : 0;
    }
}
