package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.model.WaMessage;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OlderHistoryTest {

    /** What the command line sends: no sender, and not whose message it is. It used to fail before anything was asked. */
    @Test
    void theCommandLineSaysNeitherSenderNorWhose() {
        var b = new JsonObject();
        b.addProperty("id", "M1");
        b.addProperty("ts", 1765000000L);
        b.addProperty("count", 20);
        assertEquals(Map.of("chat", "c@g.us", "id", "M1", "fromMe", false, "ts", 1765000000L, "count", 20L), OlderHistory.of("c@g.us", b, null));
        var held = new WaMessage().sender("15550100001@s.whatsapp.net").fromMe(true).ts(5L);
        var got = OlderHistory.of("c@g.us", b, held);
        assertEquals(true, got.get("fromMe"));
        assertEquals("15550100001@s.whatsapp.net", got.get("sender"));
        assertEquals(1765000000L, got.get("ts"));
    }
}
