package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The limit for waiting speech, old (180 ms) against new (420 ms), on the same arrivals. */
class PlayoutLimitTest {

    static InventedSpeaker old() { return new InventedSpeaker(180, Integer.MAX_VALUE); }
    static InventedSpeaker now() { return new InventedSpeaker(Playout.HIGH_MS, Playout.LONG_MS); }

    /** A frame every 60 ms, except that every {@code every}th is held up for {@code holdMs} with all behind it, and then they come at once. */
    static List<Double> held(int frames, int every, int holdMs) {
        var at = new ArrayList<Double>();
        var free = 0.0;
        for (var k = 0; k < frames; k++) {
            var due = 60.0 * k;
            if (k % every == every - 1) free = due + holdMs;
            at.add(Math.max(due, free));
        }
        return at;
    }

    static final IntPredicate TALK = k -> false, TALK_AND_PAUSES = k -> k % 50 >= 40;

    @Test
    void speechThatComesInBunchesIsNoLongerThrownAway() throws Exception {
        for (var hold : new int[] {120, 180, 240, 300}) {
            var old = old().play(held(1000, 100, hold), TALK_AND_PAUSES);
            var now = now().play(held(1000, 100, hold), TALK_AND_PAUSES);
            System.out.println("one minute, held up " + hold + " ms ten times: old " + old + "\n" + " ".repeat(41) + "new " + now);
            assertEquals(0, now.playout.dropped, "held up " + hold + " ms: " + now);
            assertTrue(now.playout.dropped <= old.playout.dropped);
        }
        var old = old().play(held(1000, 100, 420), TALK);
        var now = now().play(held(1000, 100, 420), TALK);
        System.out.println("one minute of talk without a pause, held up 420 ms ten times: old " + old + "\n" + " ".repeat(62) + "new " + now);
        assertTrue(now.playout.dropped <= old.playout.dropped / 2, "more than the limit in one go: " + now);
        assertTrue(old().play(held(1000, 100, 300), TALK).playout.dropped > 0, "the old limit threw speech away: the test sees the fault");
    }

    @Test
    void theDelayAHoldUpLeavesGoesAwayInTheNextPause() throws Exception {
        var at = held(200, 1000, 0);
        for (var k = 20; k < 25; k++) at.set(k, 25 * 60.0);
        var s = now();
        s.play(at, k -> k >= 100 && k < 120);
        assertEquals(0, s.playout.dropped);
        assertTrue(s.playout.skipped >= 1, s.toString());
        assertTrue(s.heldMs < Playout.LONG_MS, "still " + s.heldMs + " ms behind at the end");
    }

    @Test
    void whatWaitsStaysWithinTheLimitWhenFarTooMuchComes() throws Exception {
        var s = now();
        for (var k = 0; k < 40; k++) s.playout.offer(PlayoutTest.frame(k));
        s.play(List.of(), TALK);
        assertTrue(s.playout.dropped >= 33, "2.4 s at once is cut to the newest: " + s);
        assertTrue(s.heldMs <= Playout.HIGH_MS);
    }

    /** Arrivals measured elsewhere (connector/meowcaller/loss_path_test.go, WFX_LOSS_TRACE): one time in ms per line. Only with WFX_TRACES set. */
    @Test
    void measuredArrivals() throws Exception {
        var dirs = System.getenv("WFX_TRACES");
        if (dirs == null) return;
        for (var dir : dirs.split(";")) {
            try (var files = Files.list(Path.of(dir))) {
                for (var f : files.sorted().toList()) {
                    var at = Files.readAllLines(f).stream().map(Double::valueOf).toList();
                    System.out.println(f.getParent().getFileName() + "/" + f.getFileName() + ": limit 180: " + old().play(at, TALK) + "\n    limit 420: " + now().play(at, TALK));
                }
            }
        }
    }
}
