package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Connector;
import chatsgate.whatsappfx.core.Json;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The connector's pipe never stops because of this side (PRP 002A): a blocked or failing event handler, a line that is not an object,
 * a call that gets no answer, and a connector that stops answering. Run against {@link FakeConnector}, a real child process with a real pipe.
 * On 0.3.8 the first two failed: events were handled on the thread that reads the pipe, so a blocked handler stopped every answer, and an
 * Error in one ended the reader and closed the pipe under the connector.
 */
class ConnectorStallTest {

    final List<Integer> handled = Collections.synchronizedList(new ArrayList<>());
    final List<Integer> exits = Collections.synchronizedList(new ArrayList<>());
    Connector c;

    Connector connector(Consumer<JsonObject> handler, int capacity) throws IOException {
        c = new Connector(() -> new ProcessBuilder(FakeConnector.command()).start(), "test", handler, exits::add, capacity);
        c.start();
        c.call("ping", null, 30); // the child JVM is up
        return c;
    }

    @AfterEach
    void stop() {
        if (c != null) c.stop();
    }

    static int index(JsonObject e) {
        var d = Json.obj(e, "data");
        return d == null || Json.num(d, "i") == null ? -1 : Json.num(d, "i").intValue();
    }

    @Test
    void callsAreAnsweredWhileAnEventHandlerIsBlocked() throws Exception {
        var release = new CountDownLatch(1);
        connector(e -> {
            var i = index(e);
            if (i < 0) return;
            if (i == 0) await(release);
            handled.add(i);
        }, 5_000);
        // 3000 events of ~120 bytes: several times what a pipe holds, so a reader that waited on the handler would stop the answer
        var t0 = System.nanoTime();
        c.call("burst", Map.of("n", 3000), 10);
        assertNotNull(c.call("ping", null, 5));
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 8_000);
        assertTrue(c.events.waiting() > 2_000, "events wait for the handler: " + c.events.waiting());
        assertEquals("message", c.events.busyWith());
        assertTrue(handled.isEmpty());

        release.countDown();
        waitFor(() -> handled.size() == 3000, 20_000);
        for (var i = 0; i < 3000; i++) assertEquals(i, handled.get(i), "events in order");
        assertTrue(exits.isEmpty(), "the connector never exited: " + exits);
    }

    @Test
    void anErrorInAHandlerDoesNotCloseThePipe() throws Exception {
        connector(e -> {
            var i = index(e);
            if (i == 5) throw new OutOfMemoryError("pretend");
            if (i == 6) throw new StackOverflowError();
            if (i == 7) throw new IllegalStateException("pretend");
            if (i >= 0) handled.add(i);
        }, 100);
        c.call("burst", Map.of("n", 20), 10);
        waitFor(() -> handled.size() == 17, 10_000);
        // the pipe is still read: another burst and its answer arrive
        c.call("burst", Map.of("n", 2000), 10);
        assertNotNull(c.call("ping", null, 5));
        assertTrue(c.alive());
        assertTrue(exits.isEmpty());
    }

    @Test
    void linesThatAreNotAnswersOrEventsAreSkipped() throws Exception {
        connector(e -> { }, 100);
        assertNotNull(c.call("odd", null, 5));
        assertNotNull(c.call("ping", null, 5));
    }

    @Test
    void aCallWithNoAnswerTimesOutAndIsForgotten() throws Exception {
        connector(e -> { }, 100);
        var e = assertThrows(IOException.class, () -> c.call("silent", null, 1));
        assertTrue(e.getMessage().contains("did not answer in 1 s"), e.getMessage());
        assertEquals(1, c.timeoutsInARow());
        assertEquals(0, c.unanswered());
        c.call("ping", null, 5);
        assertEquals(0, c.timeoutsInARow());
    }

    @Test
    void aConnectorThatStopsAnsweringIsRestarted() throws Exception {
        var trouble = new AtomicReference<String>();
        var offline = new AtomicBoolean();
        c = new Connector(() -> new ProcessBuilder(FakeConnector.command()).start(), "test", e -> { }, code -> { exits.add(code); restart(); }, 100);
        c.start();
        c.call("ping", null, 30);
        var health = new ConnectorHealth(c, trouble::set, () -> offline.set(true), 1, 60);
        health.check();
        assertNull(trouble.get());

        c.callAsync("hang", null);
        health.check();
        assertNull(trouble.get(), "one miss is not yet trouble");
        health.check();
        assertNotNull(trouble.get());
        assertTrue(offline.get());
        waitFor(() -> exits.size() == 1, 10_000);
        waitFor(() -> c.alive(), 10_000);
        c.call("ping", null, 30);
        health.check();
        assertNull(trouble.get(), "answering again");
    }

    @Test
    void aStuckHandlerIsReportedAndTheConnectorLeftRunning() throws Exception {
        var release = new CountDownLatch(1);
        var trouble = new AtomicReference<String>();
        connector(e -> { if (index(e) == 0) await(release); }, 100);
        var health = new ConnectorHealth(c, trouble::set, () -> { }, 5, 1);
        c.call("burst", Map.of("n", 3), 10);
        waitFor(() -> c.events.stalledSeconds() >= 1, 5_000);
        health.check();
        assertTrue(trouble.get().contains("stuck"), trouble.get());
        assertTrue(c.alive());
        release.countDown();
        waitFor(() -> c.events.stalledSeconds() == 0 && c.events.waiting() == 0, 5_000);
        health.check();
        assertNull(trouble.get());
        assertTrue(exits.isEmpty());
    }

    private void restart() {
        try {
            c.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void await(CountDownLatch l) {
        try {
            l.await(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void waitFor(BooleanSupplier done, long millis) throws InterruptedException {
        var until = System.currentTimeMillis() + millis;
        while (!done.getAsBoolean()) {
            if (System.currentTimeMillis() > until) fail("not within " + millis + " ms");
            Thread.sleep(20);
        }
    }
}
