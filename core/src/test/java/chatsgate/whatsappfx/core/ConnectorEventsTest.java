package chatsgate.whatsappfx.core;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The limit on waiting events by the length of their text (PRP 001H): the reader waits, nothing is lost, the order stays. */
class ConnectorEventsTest {

    @Test
    void theReaderWaitsWhenTheTextIsTooLong() throws Exception {
        var release = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        var handled = Collections.synchronizedList(new ArrayList<Integer>());
        var events = new ConnectorEvents("test-events", e -> {
            started.countDown();
            try { release.await(); } catch (InterruptedException x) { throw new IllegalStateException(x); }
            handled.add(e.get("i").getAsInt());
        }, 1000, 100);
        events.start();
        events.put(event(0), 40);
        started.await(); // the first is with the handler and waits no more
        var reader = Thread.ofVirtual().start(() -> {
            try {
                for (var i = 1; i <= 20; i++) events.put(event(i), i == 10 ? 5_000 : 40); // the tenth alone is over the limit
            } catch (InterruptedException x) { throw new IllegalStateException(x); }
        });
        Thread.sleep(300);
        assertEquals(2, events.waiting(), "80 of 100 characters wait, a third would be too much");
        assertTrue(reader.isAlive());
        release.countDown();
        assertTrue(reader.join(Duration.ofSeconds(10)));
        for (var i = 0; i < 100 && handled.size() < 21; i++) Thread.sleep(50);
        assertEquals(IntStream.rangeClosed(0, 20).boxed().toList(), handled);
    }

    static JsonObject event(int i) {
        var o = new JsonObject();
        o.addProperty("i", i);
        return o;
    }
}
