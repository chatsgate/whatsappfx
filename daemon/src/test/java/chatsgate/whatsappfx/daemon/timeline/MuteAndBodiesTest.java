package chatsgate.whatsappfx.daemon.timeline;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.daemon.Mutes;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static chatsgate.whatsappfx.daemon.timeline.Synthetic.*;
import static datapotter.arcadedbhelper.Query.query;
import static org.junit.jupiter.api.Assertions.*;

/** When a chat counts as muted, a mute set on the phone, and what a body says about quotes and forwarding. */
class MuteAndBodiesTest {

    static final long NOW = 1_765_200_000L;

    @Test
    void muteEndsInSecondsMillisecondsOrNever() {
        assertFalse(Mutes.muted(null, NOW));
        assertFalse(Mutes.muted(0L, NOW));
        assertTrue(Mutes.muted(NOW + 3600, NOW), "history: seconds");
        assertFalse(Mutes.muted(NOW - 3600, NOW), "a mute that ran out");
        assertTrue(Mutes.muted((NOW + 60) * 1000, NOW), "app state: milliseconds");
        assertFalse(Mutes.muted((NOW - 60) * 1000, NOW));
        assertTrue(Mutes.muted(-1L, NOW), "always");
        var always = JsonParser.parseString("{\"muteEndTime\":18446744073709551615}").getAsJsonObject();
        assertTrue(Mutes.muted(Json.num(always, "muteEndTime"), NOW), "always, as an unsigned 64-bit number");
    }

    @Test
    void aMuteFromThePhoneChangesOnlyTheMute() {
        var s = new Synthetic();
        var chat = new JsonObject();
        chat.addProperty("jid", RAVI);
        chat.addProperty("name", "Ravi");
        chat.addProperty("archived", true);
        s.ingest.chat(chat);
        var mute = new JsonObject();
        mute.addProperty("jid", RAVI);
        mute.addProperty("muted", true);
        mute.addProperty("muteEndTime", -1);
        s.ingest.mute(mute);
        var row = query(s.db, WaChat.TYPEDEF).eq(WaChat.$key, WaChat.keyOf(s.account, RAVI)).firstOrNull();
        assertEquals(-1L, row.muteEndTime());
        assertEquals("Ravi", row.name());
        assertEquals(true, row.archived());
        mute.addProperty("muted", false);
        s.ingest.mute(mute);
        row = query(s.db, WaChat.TYPEDEF).eq(WaChat.$key, WaChat.keyOf(s.account, RAVI)).firstOrNull();
        assertFalse(Mutes.muted(row.muteEndTime(), NOW));
    }

    @Test
    void aReplyCarriesItsQuoteAndForwardingIsRead() {
        var body = JsonParser.parseString("{\"extendedTextMessage\":{\"text\":\"Yes, nine\",\"contextInfo\":{\"stanzaID\":\"q1\","
                + "\"participant\":\"15550100001@s.whatsapp.net\",\"quotedMessage\":{\"imageMessage\":{\"caption\":\"the station\"}},"
                + "\"isForwarded\":true,\"forwardingScore\":6}}}").getAsJsonObject();
        var q = Bodies.quote(body);
        assertEquals("q1", q.id());
        assertEquals(ASHA, q.sender());
        assertEquals("the station", q.text());
        assertEquals("image", q.kind());
        assertEquals(6, Bodies.forwarded(body));
        assertEquals("Yes, nine", Bodies.text(body));
        assertNull(Bodies.quote(JsonParser.parseString("{\"conversation\":\"hi\"}").getAsJsonObject()));
    }

    @Test
    void opsByNumberTypesAndNotOps() {
        var revoke = JsonParser.parseString("{\"protocolMessage\":{\"key\":{\"ID\":\"x1\"},\"type\":0}}").getAsJsonObject();
        assertEquals(OpKind.REVOKE, Ops.of("o1", false, ASHA, NOW, revoke).kind());
        var keyShare = JsonParser.parseString("{\"protocolMessage\":{\"type\":\"APP_STATE_SYNC_KEY_SHARE\"}}").getAsJsonObject();
        assertNull(Ops.of("o2", false, ASHA, NOW, keyShare));
        assertNull(Ops.of("o3", false, ASHA, NOW, JsonParser.parseString("{\"conversation\":\"hi\"}").getAsJsonObject()));
    }
}
