package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.*;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import static datapotter.arcadedbhelper.Query.query;
import static org.junit.jupiter.api.Assertions.*;

/** A person's first group message after their key changed comes as two events with one id, the key first. Made-up group and numbers. */
class GroupKeyTest {

    static final String G = "120363000000000077@g.us";

    final String account = "key" + System.nanoTime();
    final Journal journal = new Journal(account);
    final IndexDb index = IndexDb.open();
    final Ingest ingest = new Ingest(account, journal, index.db());

    static JsonObject of(String id, String text, String body) {
        return JsonParser.parseString("{\"source\":\"live\",\"chat\":\"" + G + "\",\"sender\":\"15550100001@s.whatsapp.net\",\"fromMe\":false,\"isGroup\":true,\"id\":\"" + id
                + "\",\"ts\":1765000000,\"type\":\"text\"" + (text == null ? "" : ",\"text\":\"" + text + "\"") + ",\"body\":" + body + "}").getAsJsonObject();
    }

    static JsonObject key(String id) { return of(id, null, "{\"senderKeyDistributionMessage\":{\"groupID\":\"g\"},\"messageContextInfo\":{\"messageSecret\":\"x\"}}"); }

    static JsonObject words(String id) { return of(id, "see you at four", "{\"conversation\":\"see you at four\"}"); }

    WaMessage row(String id) { return query(index.db(), WaMessage.TYPEDEF).eq(WaMessage.$key, WaMessage.keyOf(account, G, id)).firstOrNull(); }

    String line(String id) throws Exception { return journal.lineAt(G, row(id).joff()); }

    @Test
    void theMessageAfterItsKeyIsNewAndInTheJournal() throws Exception {
        ingest.message(key("K1"));
        assertTrue(ingest.message(words("K1")), "new, so it is noticed");
        assertTrue(line("K1").contains("see you at four"), line("K1"));
        assertFalse(ingest.message(words("K1")), "the same again is not");
        assertFalse(ingest.message(key("K1")), "nor its key");
        assertEquals("see you at four", row("K1").text());
    }

    @Test
    void aRebuildDoesNotEmptyTheMessage() {
        ingest.message(words("K2"));
        ingest.indexRow(key("K2"), 0);
        assertEquals("see you at four", row("K2").text());
    }

    @Test
    void wordsOnlyTheIndexHadAreSavedIntoTheJournalOnce() throws Exception {
        var at = journal.append(G, key("K3").toString());
        ingest.indexRow(words("K3"), at); // as 0.3.11 left it: the row has the words, its line only the key
        journal.append(G, words("K4").toString());
        journal.append(G, key("K5").toString()); // a key and nothing else ever came
        assertEquals(1, JournalRescue.run(journal.dir(), ingest));
        assertTrue(line("K3").contains("see you at four") && line("K3").contains("rescued"), line("K3"));
        assertEquals(0, JournalRescue.run(journal.dir(), ingest), "a second run finds nothing");
        assertEquals(4, Files.readAllLines(journal.fileFor(G)).size());
    }
}
