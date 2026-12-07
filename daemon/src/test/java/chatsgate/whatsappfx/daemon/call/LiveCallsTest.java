package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** PRP 0013: a stop refuses while a call is live, and a forced one hangs up and waits until the call's recording and transcript are done. */
class LiveCallsTest {

    @BeforeEach
    void clean() {
        LiveCalls.LIVE.clear();
        LiveCalls.FINISHING.set(0);
    }

    @Test
    void aLiveCallRefusesAStopAndNamesItself() {
        assertNull(LiveCalls.refusal("quit"), "nothing live: no refusal");
        var call = new TestCall("L1");
        LiveCalls.started("default", "Asha", call);
        assertTrue(LiveCalls.any());
        var no = LiveCalls.refusal("quit");
        assertTrue(no.startsWith("quit refused: a call with Asha (default) is in progress"), no);
        assertTrue(no.contains("whatsappcli quit --force"), no);
        call.hangup();
        assertFalse(LiveCalls.any(), "an ended call leaves the list");
        assertNull(LiveCalls.refusal("quit"));
    }

    @Test
    void aForcedStopHangsUpAndWaitsForTheFiling() throws Exception {
        var call = new TestCall("L2");
        LiveCalls.started("work", "Ravi", call);
        var filing = LiveCalls.finishing("recording of L2");
        // the recording is filed a moment after the call ends, as CallRecorder's writer does
        call.onChange(x -> { if (x.phase() == CallPhase.ENDED) Thread.ofVirtual().start(() -> { sleep(600); filing.run(); filing.run(); }); });
        assertFalse(LiveCalls.awaitFinished(Duration.ofMillis(300)), "not finished while the call is live");
        var t0 = System.nanoTime();
        assertTrue(LiveCalls.endAndFinish(Duration.ofSeconds(10)), "everything finished");
        var waited = (System.nanoTime() - t0) / 1_000_000;
        assertEquals(CallPhase.ENDED, call.phase(), "hung up");
        assertTrue(waited >= 500, "waited for the filing: " + waited + " ms");
        assertEquals(0, LiveCalls.unfinished(), "a step told twice counts once");
    }

    @Test
    void aStopWithNothingToFinishDoesNotWait() {
        var t0 = System.nanoTime();
        assertTrue(LiveCalls.endAndFinish(Duration.ofSeconds(10)));
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 300);
    }

    static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
