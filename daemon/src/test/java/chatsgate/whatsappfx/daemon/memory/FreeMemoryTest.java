package chatsgate.whatsappfx.daemon.memory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FreeMemoryTest {

    @Test
    void runsTheCachesAndReportsBeforeAndAfter() {
        var ran = new boolean[1];
        Runnable cache = () -> ran[0] = true;
        FreeMemory.CACHES.add(cache);
        try {
            var r = FreeMemory.now("test");
            assertTrue(ran[0]);
            assertTrue(r.map().containsKey("before"));
            if (r.workingSetTrimmed()) assertTrue(r.trimmed().workingSet() > 0 && r.trimmed().workingSet() <= r.before().workingSet() + 20, r.summary());
        } finally {
            FreeMemory.CACHES.remove(cache);
        }
    }

    /** One collection for several windows that go together, and none when a window is back in time. */
    @Test
    void collectsOnceAfterTheWindowsWent() throws Exception {
        var asked = new java.util.concurrent.atomic.AtomicInteger();
        for (var i = 0; i < 3; i++) FreeMemory.afterWindows(() -> { asked.incrementAndGet(); return false; });
        Thread.sleep(FreeMemory.AFTER_WINDOWS_SECONDS * 1000L + 1000);
        assertEquals(1, asked.get());
    }
}
