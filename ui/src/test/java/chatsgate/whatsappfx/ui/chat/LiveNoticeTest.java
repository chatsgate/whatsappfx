package chatsgate.whatsappfx.ui.chat;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Which incoming messages may raise a notice (PRP 002A): not one already stored that came again, and not one sent before the app started. */
class LiveNoticeTest {

    static JsonObject sent(long ts) {
        var d = new JsonObject();
        d.addProperty("ts", ts);
        return d;
    }

    @Test
    void onlyANewMessageSentWhileTheAppRunsIsTold() {
        var now = Live.STARTED_S + 3600;
        assertTrue(Live.recentAndNew(sent(now - 10), true, now));
        assertFalse(Live.recentAndNew(sent(now - 10), false, now), "stored already: came again after a connector restart");
        assertFalse(Live.recentAndNew(sent(now - Live.MAX_AGE_S - 1), true, now), "too old");
        var justStarted = Live.STARTED_S + 30;
        assertFalse(Live.recentAndNew(sent(Live.STARTED_S - 60), true, justStarted), "sent before the app started");
        assertTrue(Live.recentAndNew(sent(Live.STARTED_S + 5), true, justStarted));
    }
}
