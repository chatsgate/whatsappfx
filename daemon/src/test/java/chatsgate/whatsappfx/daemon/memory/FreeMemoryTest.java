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
}
