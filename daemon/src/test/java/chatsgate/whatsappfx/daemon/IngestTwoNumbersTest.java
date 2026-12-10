package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CyclicBarrier;

import static datapotter.arcadedbhelper.Query.query;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Two numbers in one group get every message of the group at the same moment, and both write the one shared index from their own event
 * thread. Every message must end up indexed under both numbers (2026-12-10: one did not, after ArcadeDB's own retries ran out). Made-up
 * 555 numbers and a made-up group.
 */
class IngestTwoNumbersTest {

    static final int MESSAGES = 300;

    @Test
    void theSameGroupMessagesFromTwoNumbersAtOnceAreAllIndexed() throws Exception {
        var db = IndexDb.open().db();
        var run = System.nanoTime();
        var accounts = new String[]{"two-a-" + run, "two-b-" + run};
        var group = "120363000000000001@g.us";
        var failures = new ConcurrentLinkedQueue<Throwable>();
        var start = new CyclicBarrier(accounts.length);
        var threads = new ArrayList<Thread>();
        for (var account : accounts) {
            var ingest = new Ingest(account, new Journal(account), db);
            threads.add(Thread.ofPlatform().start(() -> {
                try {
                    start.await();
                    for (int i = 0; i < MESSAGES; i++) {
                        var m = JsonParser.parseString("{\"source\":\"live\",\"chat\":\"" + group + "\",\"sender\":\"15550100001@s.whatsapp.net\","
                                + "\"isGroup\":true,\"fromMe\":false,\"id\":\"G" + run + "-" + i + "\",\"ts\":1765000000,\"type\":\"text\",\"text\":\"line " + i + "\"}")
                                .getAsJsonObject();
                        ingest.message(m);
                    }
                } catch (Throwable t) {
                    failures.add(t);
                }
            }));
        }
        for (var t : threads) t.join();
        assertTrue(failures.isEmpty(), () -> "a write failed: " + failures.peek());
        for (var account : accounts) {
            var rows = query(db, WaMessage.TYPEDEF).eq(WaMessage.$account, account).eq(WaMessage.$chat, group).list().size();
            assertEquals(MESSAGES, rows, "messages indexed for " + account);
        }
    }
}
