package chatsgate.whatsappfx.daemon.timeline;

import chatsgate.whatsappfx.daemon.record.CallFiling;
import chatsgate.whatsappfx.daemon.record.Recording;
import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.timeline.Synthetic.*;
import static org.junit.jupiter.api.Assertions.*;

/** The state rows of a call, one row in the chat: missed, answered with its length, declined, no answer, recorded here. */
class CallRowsTest {

    static final long T = 1_765_100_000L;

    @Test
    void oneRowPerCallWithItsOutcome() throws Exception {
        var s = new Synthetic();
        s.text(ASHA, "c0", false, ASHA, T - 100, "Call me");
        s.call(ASHA, "AAA1", "offer", false, T, "audio", null);
        s.call(ASHA, "AAA1", "terminate", false, T + 30, null, "timeout");
        s.call(ASHA, "BBB2", "offer", false, T + 100, "audio", null);
        s.call(ASHA, "BBB2", "accept", false, T + 105, null, "elsewhere");
        s.call(ASHA, "BBB2", "terminate", false, T + 230, null, null);
        s.call(ASHA, "CCC3", "accept", true, T + 300, null, null);
        s.call(ASHA, "CCC3", "terminate", true, T + 302, null, null);
        s.call(ASHA, "DDD4", "offer", false, T + 400, "video", null);
        s.call(ASHA, "DDD4", "reject", false, T + 405, null, null);
        s.call(ASHA, "EEE5", "offer", false, T + 500, "audio", null);
        var v = s.view(ASHA, T + 520);
        assertEquals(List.of("call-EEE5", "call-DDD4", "call-CCC3", "call-BBB2", "call-AAA1", "c0"), v.stream().map(r -> r.get("id")).toList());
        assertEquals("Missed voice call", byId(v, "call-AAA1").get("text"));
        assertEquals("missed", call(v, "call-AAA1").get("outcome"));
        assertEquals("Voice call · Answered on another device · 2:05 min", byId(v, "call-BBB2").get("text"));
        assertEquals(125L, call(v, "call-BBB2").get("seconds"));
        assertEquals("out", call(v, "call-CCC3").get("direction"));
        assertEquals(T + 300, byId(v, "call-CCC3").get("ts"));
        assertEquals("Declined video call", byId(v, "call-DDD4").get("text"));
        assertEquals("video", call(v, "call-DDD4").get("media"));
        assertEquals("ringing", call(v, "call-EEE5").get("outcome"));
        assertEquals("missed", call(s.view(ASHA, T + 2000), "call-EEE5").get("outcome"), "no word of an end after a while: missed");
    }

    @Test
    void aCallDeclinedHereSaysSo() throws Exception {
        var s = new Synthetic();
        s.call(ASHA, "GGG7", "declined", true, T - 2, null, null); // this PC's clock is behind WhatsApp's
        s.call(ASHA, "GGG7", "offer", false, T, "audio", null);
        var v = s.view(ASHA, T + 2000);
        assertEquals("Declined voice call", byId(v, "call-GGG7").get("text"));
        assertEquals("in", call(v, "call-GGG7").get("direction"));
    }

    @Test
    void aCallRecordedHereOpensItsAudioAndTranscript() throws Exception {
        var s = new Synthetic();
        var dir = Files.createTempDirectory("calls");
        var stem = "20261207_1000_FFF6ABCD_call-Asha";
        var audio = Files.write(dir.resolve(stem + ".opus"), new byte[]{1, 2, 3});
        var md = Files.writeString(dir.resolve(stem + ".md"), "transcript");
        s.call(ASHA, "FFF6ABCD", "offer", false, T, "audio", null);
        s.call(ASHA, "FFF6ABCD", "terminate", false, T + 70, null, null);
        var rec = new Recording().callId("FFF6ABCD").account(s.account).chat(ASHA).contact("Asha").startedAt(T + 3).seconds(64.4)
                .stem(stem).audioType("audio/ogg").local(audio.toString());
        s.ingest.message(CallFiling.row(rec));
        var v = s.view(ASHA, T + 100);
        assertEquals(1, v.size());
        var c = call(v, "call-FFF6ABCD");
        assertEquals("answered", c.get("outcome"));
        assertEquals("in", c.get("direction"), "the recording is not the direction");
        assertEquals(64L, c.get("seconds"), "the recording's own length");
        assertEquals(audio.toString(), c.get("audio"));
        assertEquals(md.toString(), c.get("transcript"));
        assertNull(byId(v, "call-FFF6ABCD").get("mediaKind"), "not also an audio attachment card");
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> call(List<Map<String, Object>> v, String id) {
        return (Map<String, Object>) byId(v, id).get("call");
    }
}
