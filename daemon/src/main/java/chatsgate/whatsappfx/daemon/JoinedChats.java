package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Search;
import chatsgate.whatsappfx.core.google.Phones;
import chatsgate.whatsappfx.core.model.WaChat;
import com.arcadedb.database.Database;

import module java.base;

import static chatsgate.whatsappfx.daemon.Sql.esc;

/**
 * The chat list: one row per conversation, a person's two addresses ({@link Pairs}) joined. Counts add up (a message stored under both
 * counts twice), the newest activity counts, a pin or an unread mark on either holds, and what can only have one answer (archived,
 * muted) is the first address's, or the other's when the first says nothing.
 */
final class JoinedChats {

    private JoinedChats() {}

    static List<Map<String, Object>> list(Database db, String account, String contains, int limit) {
        var cache = ChatTallies.of(db);
        var tallies = cache.chats(db, account);
        var names = cache.names(db, account);
        var pairs = cache.pairs(db, account);
        var wanted = contains == null ? null : Search.of(contains);
        var records = new LinkedHashMap<String, Map<String, Object>>();
        for (var c : Sql.all(db, "select from WaChat where account = '" + esc(account) + "'"))
            if (c.get("jid") != null) records.put(c.get("jid").toString(), c);
        var order = new LinkedHashSet<>(records.keySet());
        order.addAll(tallies.keySet());
        var chats = new LinkedHashMap<String, List<String>>();
        for (var jid : order) {
            var all = pairs.chat(jid);
            chats.putIfAbsent(all.getFirst(), all);
        }
        var out = new ArrayList<Map<String, Object>>();
        for (var jids : chats.values()) {
            var m = row(jids, records::get, tallies::get, names::get, pairs);
            if (wanted == null || matches(wanted, jids, m)) out.add(m);
        }
        out.sort(Comparator.comparingLong((Map<String, Object> m) -> num(m.get("lastMsgTs"))).reversed());
        return out.size() <= limit ? out : new ArrayList<>(out.subList(0, limit));
    }

    /** The row of the chat an address belongs to, without reading the others; one with "known" false and no messages when nothing is stored. */
    static Map<String, Object> one(Database db, String account, String jid) {
        var cache = ChatTallies.of(db);
        var pairs = cache.pairs(db, account);
        return row(pairs.chat(jid), j -> record(db, account, j), j -> cache.tally(db, account, j), j -> cache.name(db, account, j), pairs);
    }

    private static Map<String, Object> record(Database db, String account, String jid) {
        var found = Sql.query(db, "select from WaChat where key = '" + esc(WaChat.keyOf(account, jid)) + "'", 1);
        return found.isEmpty() ? null : found.getFirst();
    }

    private static Map<String, Object> row(List<String> jids, Function<String, Map<String, Object>> record, Function<String, Tally> tally,
                                           Function<String, String> names, Pairs pairs) {
        var jid = jids.getFirst();
        var records = jids.stream().map(record).filter(Objects::nonNull).toList();
        var tallies = jids.stream().map(tally).filter(Objects::nonNull).toList();
        var group = jid.endsWith("@g.us");
        var pn = pairs.number(jid);
        var shownPn = pn == null || pn.equals(jid) ? null : pn;
        var addresses = new ArrayList<String>();
        addresses.add(pn);
        addresses.addAll(jids);
        var name = Called.name(group, addresses, names, records.stream().map(r -> str(r.get("name"))).toList());
        // a hidden id with no number and no name anywhere: what their messages call them
        if (name == null && pn == null && jid.endsWith("@lid")) name = tallies.stream().map(t -> t.push).filter(Objects::nonNull).findFirst().map(p -> "~" + p).orElse(null);
        var newest = tallies.stream().mapToLong(t -> t.newest).max().orElse(0);
        var m = new LinkedHashMap<String, Object>();
        m.put("jid", jid);
        m.put("name", name);
        m.put("labels", labels(records));
        m.put("pn", shownPn);
        m.put("isGroup", records.isEmpty() ? group : records.getFirst().get("isGroup"));
        m.put("lastMsgTs", newest == 0 ? null : newest);
        // Through the same table the query verb reads, so this rename cannot become a second,
        // divergent opinion about what a chat listing calls WaChat.unreadCount.
        m.put(Columns.printedName(WaChat.__, WaChat.$unreadCount.name()), most(records, WaChat.$unreadCount.name(), Long::sum));
        m.put("pinned", most(records, "pinned", Math::max));
        m.put("archived", first(records, "archived"));
        m.put("markedUnread", records.stream().anyMatch(r -> Boolean.TRUE.equals(r.get("markedUnread"))) ? Boolean.TRUE : first(records, "markedUnread"));
        m.put("mediaVisibility", first(records, "mediaVisibility"));
        m.put("mediaPolicy", records.stream().map(r -> str(r.get("mediaPolicy"))).filter(p -> p != null && !p.equals("inherit")).findFirst().orElse("inherit"));
        m.put("messages", tallies.stream().mapToLong(t -> t.messages).sum());
        m.put("attachments", tallies.stream().mapToLong(t -> t.attachments).sum());
        m.put("known", !records.isEmpty());
        m.put("also", jids.size() > 1 ? jids.getLast() : null);
        return m;
    }

    static Object first(List<Map<String, Object>> records, String field) {
        return records.stream().map(r -> r.get(field)).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static Long most(List<Map<String, Object>> records, String field, BinaryOperator<Long> how) {
        return records.stream().map(r -> r.get(field)).filter(Objects::nonNull).map(JoinedChats::num).reduce(how).orElse(null);
    }

    private static String labels(List<Map<String, Object>> records) {
        var all = new LinkedHashSet<String>();
        for (var r : records) if (r.get("labels") != null) all.add(r.get("labels").toString());
        if (all.size() < 2) return all.isEmpty() ? null : all.getFirst();
        return all.stream().flatMap(l -> Arrays.stream(l.split(","))).map(String::strip).filter(l -> !l.isEmpty()).distinct().collect(Collectors.joining(", "));
    }

    /** By name, label or id, else by the digits of the phone number (a hidden id is not one). */
    private static boolean matches(Search s, List<String> jids, Map<String, Object> m) {
        var pn = str(m.get("pn"));
        var of = pn != null ? pn : jids.getFirst().endsWith("@s.whatsapp.net") ? jids.getFirst() : null;
        return jids.stream().anyMatch(j -> s.text(Search.fold(j))) || s.text(Search.fold(str(m.get("name")))) || s.text(Search.fold(str(m.get("labels"))))
                || s.text(Search.fold(pn)) || s.number(Phones.ofJid(of));
    }

    private static String str(Object v) { return v == null ? null : String.valueOf(v); }

    private static long num(Object v) { return v instanceof Number n ? n.longValue() : 0; }
}
