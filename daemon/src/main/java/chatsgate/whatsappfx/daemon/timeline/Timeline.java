package chatsgate.whatsappfx.daemon.timeline;

import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.Pairs;
import chatsgate.whatsappfx.daemon.Queries;
import chatsgate.whatsappfx.daemon.Sql;
import chatsgate.whatsappfx.daemon.Twins;
import chatsgate.whatsappfx.wire.DaemonClient;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.daemon.Sql.esc;

/**
 * A chat as a person sees it, merged when it is read: reactions sit on their message, an edit replaces the text, a message deleted
 * for everyone is deleted, a call is one row. Nothing in the journal or the index changes, so every message indexed before this
 * existed shows the same way. The chats window and {@code whatsappcli messages} both read through here.
 *
 * <p>A person's chat is the messages of both their addresses ({@link Pairs}); each line is read from the journal of the address its
 * row was stored under.
 *
 * <p>The ops of a page are those of its chat from its oldest message on (a reaction is never older than what it reacts to; two
 * minutes of slack for clocks). They are found in the index as rows with no text and no attachment, or of type reaction, and read
 * out of the journal; a parsed line is remembered, since journal lines never change.
 */
public final class Timeline {

    static final long SKEW_S = 120, CALL_BACK_S = 3 * 3600;
    private static final Map<String, Optional<Op>> OPS = new Lru<>(20_000);

    private Timeline() {}

    /**
     * The {@code messages} verb: newest first, merged. Rows that only react, edit or delete fold away, so more are read than
     * asked for and the answer cut to {@code limit}, which keeps a full page full. A search ({@code contains}) matches the text
     * as it reads now: a deleted message, or an edit that no longer says it, is no hit.
     */
    public static List<Map<String, Object>> messages(Hub hub, String chat, String contains, Long before, int limit) {
        return messagesOf(hub.index.db(), hub.journal, hub.account, chat, contains, before, limit, System.currentTimeMillis() / 1000);
    }

    public static List<Map<String, Object>> messagesOf(Database db, Journal journal, String account, String chat, String contains,
                                                       Long before, int limit, long now) {
        var rows = Queries.messages(db, account, chat, contains, before, limit + limit / 2 + 20);
        var view = chat != null ? view(db, journal, account, chat, rows, now) : viewAll(db, journal, account, rows, now);
        if (contains != null) {
            var needle = contains.toLowerCase(Locale.ROOT);
            view = view.stream().filter(m -> m.get("text") != null && String.valueOf(m.get("text")).toLowerCase(Locale.ROOT).contains(needle)).toList();
        }
        return view.size() <= limit ? view : new ArrayList<>(view.subList(0, limit));
    }

    public static List<Map<String, Object>> view(Hub hub, String chat, List<Map<String, Object>> rows) {
        return view(hub.index.db(), hub.journal, hub.account, chat, own(hub, chat) ? rows.stream().filter(r -> CallRows.callId(str(r.get("id"))) == null).toList() : rows, System.currentTimeMillis() / 1000);
    }

    /** "Message yourself": nobody calls themselves, but until 0.3.10 the rows of calls placed here were filed there. */
    private static boolean own(Hub hub, String chat) {
        return chat != null && hub.ownIds().stream().anyMatch(o -> chat.equals(o.replaceFirst(":\\d+@", "@")));
    }

    /** Rows of several chats (a search), each chat merged on its own, newest first. */
    static List<Map<String, Object>> viewAll(Database db, Journal journal, String account, List<Map<String, Object>> rows, long now) {
        var byChat = new LinkedHashMap<String, List<Map<String, Object>>>();
        for (var r : rows) byChat.computeIfAbsent(Pairs.chat(db, account, String.valueOf(r.get("chat"))).getFirst(), k -> new ArrayList<>()).add(r);
        var out = new ArrayList<Map<String, Object>>();
        byChat.forEach((chat, list) -> out.addAll(view(db, journal, account, chat, Twins.once(list), now)));
        out.sort((a, b) -> Long.compare(num(b.get("ts")), num(a.get("ts"))));
        return out;
    }

    public static List<Map<String, Object>> view(Database db, Journal journal, String account, String chat,
                                                 List<Map<String, Object>> rows, long now) {
        if (rows.isEmpty() || chat == null) return rows;
        var from = rows.stream().mapToLong(r -> num(r.get("ts"))).filter(t -> t > 0).min().orElse(0) - SKEW_S;
        var jids = Pairs.chat(db, account, chat);
        var ops = new ArrayList<Op>();
        for (var jid : jids) for (var op : ops(db, journal, account, jid, from))
            // one person under two addresses reacts once, not once under each
            ops.add(jids.size() == 1 || op.fromMe() ? op : op.toRecord().toMutable().actor(jids.getFirst()));
        var opIds = new HashSet<String>();
        for (var op : ops) opIds.add(op.id());
        var calls = rows.stream().anyMatch(r -> CallRows.callId(str(r.get("id"))) != null)
                ? CallRows.of(jids.stream().flatMap(jid -> Sql.all(db, "select msgId, fromMe, ts, text, mediaState, localPath from WaMessage where account = '" + esc(account)
                        + "' and chat = '" + esc(jid) + "' and type = 'call' and ts >= " + (from - CALL_BACK_S)).stream()).toList(), now)
                : Map.<String, CallSummary>of();
        var merged = Merge.rows(rows, opIds, Effects.of(ops), calls, chat.endsWith("@g.us"));
        merged.sort((a, b) -> Long.compare(num(b.get("ts")), num(a.get("ts"))));
        return merged;
    }

    /** The reactions, edits and deletes of a chat from {@code since} (seconds) on. */
    public static List<Op> ops(Database db, Journal journal, String account, String chat, long since) {
        var rows = Sql.all(db, "select msgId, joff, fromMe, sender, senderPn, ts from WaMessage where account = '" + esc(account)
                + "' and chat = '" + esc(chat) + "' and ts >= " + since + " and mediaKind is null"
                + " and (type = 'reaction' or text is null or text = '')");
        var out = new ArrayList<Op>();
        var unread = new HashMap<Long, Map<String, Object>>();
        synchronized (OPS) {
            for (var r : rows) {
                var known = OPS.get(key(account, chat, r));
                if (known != null) known.ifPresent(out::add);
                else if (r.get("joff") instanceof Number n) unread.put(n.longValue(), r);
            }
        }
        if (unread.isEmpty()) return out;
        Map<Long, String> lines;
        try {
            lines = journal.linesAt(chat, unread.keySet());
        } catch (IOException e) {
            Log.warn("journal of " + chat + " not read: " + e.getMessage());
            return out;
        }
        synchronized (OPS) {
            unread.forEach((at, r) -> {
                var op = Optional.ofNullable(parse(r, lines.get(at)));
                OPS.put(key(account, chat, r), op);
                op.ifPresent(out::add);
            });
        }
        return out;
    }

    static Op parse(Map<String, Object> r, String line) {
        if (line == null) return null;
        try {
            var root = DaemonClient.GSON.fromJson(line, JsonObject.class);
            var body = root.has("body") && root.get("body").isJsonObject() ? root.getAsJsonObject("body") : null;
            var sender = str(r.get("sender"));
            return Ops.of(str(r.get("msgId")), Boolean.TRUE.equals(r.get("fromMe")), sender == null || sender.isBlank() ? str(r.get("senderPn")) : sender,
                    num(r.get("ts")), body);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The whole journal line of each row (by its printed id) of one chat, read in one go: for thumbnails, quotes, forwarding. */
    public static Map<String, JsonObject> lines(Database db, Journal journal, String account, String chat, List<Map<String, Object>> rows) {
        var byAddress = new LinkedHashMap<String, List<Map<String, Object>>>();
        for (var r : rows) byAddress.computeIfAbsent(r.get("chat") == null ? chat : str(r.get("chat")), k -> new ArrayList<>()).add(r);
        var out = new HashMap<String, JsonObject>();
        byAddress.forEach((jid, of) -> out.putAll(stored(db, journal, account, jid, of)));
        return out;
    }

    private static Map<String, JsonObject> stored(Database db, Journal journal, String account, String chat, List<Map<String, Object>> rows) {
        var out = new HashMap<String, JsonObject>();
        var ids = new HashSet<String>();
        long lo = Long.MAX_VALUE, hi = 0;
        for (var r : rows) {
            var id = str(r.get("id"));
            if (id == null || CallRows.callId(id) != null) continue;
            ids.add(id);
            lo = Math.min(lo, num(r.get("ts")));
            hi = Math.max(hi, num(r.get("ts")));
        }
        if (ids.isEmpty()) return out;
        var offsets = new HashMap<Long, String>();
        for (var r : Sql.all(db, "select msgId, joff from WaMessage where account = '" + esc(account) + "' and chat = '" + esc(chat)
                + "' and ts >= " + lo + " and ts <= " + hi))
            if (ids.contains(str(r.get("msgId"))) && r.get("joff") instanceof Number n) offsets.put(n.longValue(), str(r.get("msgId")));
        try {
            journal.linesAt(chat, offsets.keySet()).forEach((at, line) -> {
                try {
                    out.put(offsets.get(at), DaemonClient.GSON.fromJson(line, JsonObject.class));
                } catch (RuntimeException ignored) { }
            });
        } catch (IOException e) {
            Log.warn("journal of " + chat + " not read: " + e.getMessage());
        }
        return out;
    }

    static String key(String account, String chat, Map<String, Object> r) {
        return account + "|" + chat + "|" + r.get("msgId");
    }

    static String str(Object v) { return v == null ? null : String.valueOf(v); }

    static long num(Object v) { return v instanceof Number n ? n.longValue() : 0; }
}
