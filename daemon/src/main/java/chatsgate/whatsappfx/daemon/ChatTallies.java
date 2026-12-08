package chatsgate.whatsappfx.daemon;

import com.arcadedb.database.Database;
import com.arcadedb.database.Document;
import com.arcadedb.database.Record;
import com.arcadedb.event.AfterRecordCreateListener;
import com.arcadedb.event.AfterRecordDeleteListener;
import com.arcadedb.event.AfterRecordUpdateListener;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The per-chat figures and the contact names, read off the index once and then kept up to date by the index's own record events.
 * Reading them for every chat list took seconds on a large account, and the list is read again for every message that arrives.
 * A deletion throws everything away, to be read again when next asked.
 */
final class ChatTallies {

    private static final Map<Database, ChatTallies> ALL = new WeakHashMap<>();

    private final Map<String, Map<String, Tally>> chats = new HashMap<>();
    private final Map<String, Map<String, String>> names = new HashMap<>();

    static synchronized ChatTallies of(Database db) {
        var t = ALL.get(db);
        if (t == null) {
            t = new ChatTallies();
            t.listen(db);
            ALL.put(db, t);
        }
        return t;
    }

    /** Holds no reference to the database, so it can be collected. */
    private void listen(Database db) {
        db.getEvents().registerListener((AfterRecordCreateListener) r -> changed(r, true));
        db.getEvents().registerListener((AfterRecordUpdateListener) r -> changed(r, false));
        db.getEvents().registerListener((AfterRecordDeleteListener) r -> forget());
    }

    synchronized Map<String, Tally> chats(Database db, String account) {
        var have = chats.get(account);
        if (have == null) {
            have = new HashMap<>();
            for (var i = db.iterateType("WaMessage", false); i.hasNext(); ) {
                var d = i.next().asDocument();
                if (account.equals(d.getString("account"))) add(have, d, true);
            }
            chats.put(account, have);
        }
        var out = new HashMap<String, Tally>();
        have.forEach((jid, t) -> out.put(jid, t.copy()));
        return out;
    }

    synchronized Map<String, String> names(Database db, String account) {
        var have = names.get(account);
        if (have == null) {
            have = new HashMap<>();
            for (var i = db.iterateType("WaContact", false); i.hasNext(); ) {
                var d = i.next().asDocument();
                if (account.equals(d.getString("account"))) name(have, d);
            }
            names.put(account, have);
        }
        return new HashMap<>(have);
    }

    private synchronized void changed(Record record, boolean created) {
        if (!(record instanceof Document d)) return;
        var account = d.getString("account");
        switch (d.getTypeName()) {
            case "WaMessage" -> { var m = chats.get(account); if (m != null) add(m, d, created); }
            case "WaContact" -> { var m = names.get(account); if (m != null) name(m, d); }
            default -> { }
        }
    }

    private synchronized void forget() {
        chats.clear();
        names.clear();
    }

    private static void add(Map<String, Tally> into, Document d, boolean count) {
        var chat = d.getString("chat");
        if (chat == null) return;
        var t = into.computeIfAbsent(chat, k -> new Tally());
        var ts = d.getLong("ts");
        if (ts != null) t.newest = Math.max(t.newest, ts);
        var pn = d.getString("chatPn");
        if (pn != null && !pn.isBlank()) t.pn = pn;
        if (!count) return;
        t.messages++;
        if (d.getString("mediaKind") != null) t.attachments++;
    }

    private static void name(Map<String, String> into, Document d) {
        var jid = d.getString("jid");
        if (jid == null) return;
        var best = Queries.best(d::getString);
        if (best != null) into.put(jid, best);
    }
}
