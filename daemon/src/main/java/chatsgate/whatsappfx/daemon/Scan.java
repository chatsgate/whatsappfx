package chatsgate.whatsappfx.daemon;

import com.arcadedb.database.Database;
import com.arcadedb.database.Document;

import module java.base;

/**
 * One pass over every message, for the questions no index answers: a word anywhere, the newest attachments of any chat. The
 * engine's own {@code where ... order by ts} read and sorted every match as a whole row and took several seconds on half a
 * million messages; this reads only the properties asked about and keeps no more than the rows wanted.
 */
final class Scan {

    private Scan() {}

    static void each(Database db, String account, Consumer<Document> into) {
        for (var i = db.iterateType("WaMessage", false); i.hasNext(); ) {
            var d = i.next().asDocument();
            if (account.equals(d.getString("account"))) into.accept(d);
        }
    }

    /** The newest {@code limit} messages that match, newest first. */
    static List<Document> newest(Database db, String account, Long before, int limit, Predicate<Document> match) {
        if (limit <= 0) return List.of();
        record Hit(long ts, Document d) {}
        var kept = new PriorityQueue<Hit>(Comparator.comparingLong(Hit::ts));
        each(db, account, d -> {
            var at = d.get("ts") instanceof Number n ? n.longValue() : 0;
            if (before != null && at >= before || kept.size() >= limit && at <= kept.peek().ts() || !match.test(d)) return;
            kept.add(new Hit(at, d));
            if (kept.size() > limit) kept.poll();
        });
        return kept.stream().sorted(Comparator.comparingLong(Hit::ts).reversed()).map(Hit::d).toList();
    }
}
