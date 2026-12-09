package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.daemon.timeline.Timeline;

import static chatsgate.whatsappfx.daemon.PerfProbe.time;

/** Timings of the reads behind the chat window and the command line on a large imported archive (account "arch" of a scratch WHATSAPPFX_HOME). */
public final class ArchivePerf {

    public static void main(String[] args) {
        if (System.getenv("WHATSAPPFX_HOME") == null) throw new IllegalStateException("set WHATSAPPFX_HOME to a scratch folder");
        var db = IndexDb.open().db();
        var a = "arch";
        var big = "15550000001@s.whatsapp.net";
        for (var round = 1; round <= 2; round++) {
            System.out.println("-- round " + round);
            time("chat list, every chat", () -> Queries.chats(db, a, null, Sql.NO_CAP).size());
            time("chats by number", () -> Queries.chats(db, a, "+1 555 003 1234", 200).size());
            time("search, common word", () -> Queries.messages(db, a, null, "payment", null, 95).size());
            time("search, rare word", () -> Queries.messages(db, a, null, "zebracrossing", null, 95).size());
            time("media listing", () -> Queries.media(db, a, null, null, 50).size());
            time("newest page of the busiest chat", () -> Queries.messages(db, a, big, null, null, 100).size());
            time("  merged as shown", () -> Timeline.view(db, new chatsgate.whatsappfx.core.Journal(a), a, big, Queries.messages(db, a, big, null, null, 100), 0).size());
            time("a chat's last line", () -> Queries.messages(db, a, "15550030001@s.whatsapp.net", null, null, 12).size());
            time("media tally", () -> Queries.mediaTally(db, a));
        }
        IndexDb.open().shutdown();
    }
}
