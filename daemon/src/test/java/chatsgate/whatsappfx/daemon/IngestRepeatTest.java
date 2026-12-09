package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * After a connector restart WhatsApp sends again what it had not seen acknowledged. Such a message is stored once and is not new the
 * second time, which is what keeps it from counting as unread and raising a notice again (PRP 002A). Made-up 555 number.
 */
class IngestRepeatTest {

    @Test
    void aMessageThatComesAgainIsNotNew() {
        var account = "rep" + System.nanoTime();
        var journal = new Journal(account);
        var ingest = new Ingest(account, journal, IndexDb.open().db());
        var m = JsonParser.parseString("{\"source\":\"live\",\"chat\":\"15550100001@s.whatsapp.net\",\"sender\":\"15550100001@s.whatsapp.net\","
                + "\"fromMe\":false,\"id\":\"R1\",\"ts\":1765000000,\"type\":\"text\",\"text\":\"hello\"}").getAsJsonObject();
        assertTrue(ingest.message(m));
        assertFalse(ingest.message(m.deepCopy()), "the same message again");
        var other = m.deepCopy();
        other.addProperty("id", "R2");
        assertTrue(ingest.message(other));
    }
}
