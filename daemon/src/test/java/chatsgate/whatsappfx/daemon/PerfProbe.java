package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.daemon.timeline.Timeline;

import java.util.function.Supplier;

/** Timings of the chat list and chat open reads on {@link LargeAccount}. Run with WHATSAPPFX_HOME set to a scratch folder. */
public final class PerfProbe {

    public static void main(String[] args) {
        if (System.getenv("WHATSAPPFX_HOME") == null) throw new IllegalStateException("set WHATSAPPFX_HOME to a scratch folder");
        var db = LargeAccount.open();
        var a = LargeAccount.ACCOUNT;
        if (Sql.count(db, "select count(*) from WaMessage") == 0) time("generate", () -> { LargeAccount.make(db); return 0; });
        for (var round = 1; round <= 3; round++) {
            System.out.println("-- round " + round);
            time("chat list", () -> Queries.chats(db, a, null, 5000).size());
            for (var c : new int[]{1, 2, 2999}) {
                var jid = LargeAccount.jid(c);
                time("last lines (12) chat " + c, () -> Timeline.view(db, null, a, jid, Queries.messages(db, a, jid, null, null, 12), 0).size());
                time("open chat page (100) chat " + c, () -> {
                    var rows = Timeline.view(db, null, a, jid, Queries.messages(db, a, jid, null, null, 100), 0);
                    Timeline.lines(db, new chatsgate.whatsappfx.core.Journal(a), a, jid, java.util.List.of());
                    return rows.size();
                });
            }
        }
        if (Sql.count(db, "select count(*) from WaMessage where msgId = 'S1'") == 0) time("split", () -> { LargeAccount.split(db); return 0; });
        for (var round = 1; round <= 3; round++) {
            time("chat list, 900 people split", () -> Queries.chats(db, a, null, 5000).size());
            for (var c : new int[]{3, 2997}) {
                var jid = LargeAccount.jid(c);
                time("open page of a pair, chat " + c, () -> Timeline.view(db, null, a, jid, Queries.page(db, a, jid, null, 100), 0).size());
                time("search in a pair, chat " + c, () -> Queries.messages(db, a, jid, "older", null, 500).size());
            }
        }
        time("media tally (status)", () -> Queries.mediaTally(db, a));
        time("chat list again", () -> Queries.chats(db, a, null, 5000).size());
        time("search by number (daemon)", () -> Queries.chats(db, a, "+1 555 000 0042", 10).size());
        IndexDb.open().shutdown();
    }

    static void time(String what, Supplier<Object> work) {
        var from = System.nanoTime();
        var got = work.get();
        System.out.printf("%-32s %8.1f ms  (%s)%n", what, (System.nanoTime() - from) / 1e6, got);
    }
}
