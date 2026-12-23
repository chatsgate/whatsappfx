package chatsgate.whatsappfx.core;

import com.google.gson.JsonObject;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.function.Consumer;

/**
 * The connector's events, handled one at a time and in order on a thread of their own (PRP 002A). The thread reading the connector's
 * output only reads: a handler that waits (on the index, on the window) no longer stops the pipe, so calls keep getting their answers.
 *
 * <p>The queue is bounded, in events and in the length of their text ({@link #MAX_CHARS}): a history sync brings thousands of messages,
 * some with a picture's thumbnail inside, and each takes several times its text once read. When it is full the reader waits too, which
 * leaves the connector's messages unacknowledged on WhatsApp's side (they come again) rather than dropped here. A platform thread, so a
 * thread dump shows where a handler waits.
 */
public final class ConnectorEvents {

    public static final int CAPACITY = 2_000;
    /** The text of the events waiting, together. One event longer than this is let in when nothing else waits. */
    public static final int MAX_CHARS = 8_000_000;

    private record Waiting(JsonObject event, int chars) {}

    private final String name;
    private final Consumer<JsonObject> handler;
    private final BlockingQueue<Waiting> queue;
    private final int maxChars;
    private final Semaphore room;
    private volatile Thread thread;
    /** System.nanoTime() when the event now handled began, 0 when idle. */
    private volatile long busySince;
    private volatile String busyWith;

    ConnectorEvents(String name, Consumer<JsonObject> handler, int capacity) { this(name, handler, capacity, MAX_CHARS); }

    ConnectorEvents(String name, Consumer<JsonObject> handler, int capacity, int maxChars) {
        this.name = name;
        this.handler = handler;
        this.queue = new ArrayBlockingQueue<>(capacity);
        this.maxChars = maxChars;
        this.room = new Semaphore(maxChars);
    }

    synchronized void start() {
        if (thread == null) thread = Thread.ofPlatform().daemon().name(name).start(this::run);
    }

    /** The reader's side: hands one event over, {@code chars} long as it came, waiting while the queue is full (said once per wait). */
    void put(JsonObject e, int chars) throws InterruptedException {
        var w = new Waiting(e, Math.min(chars, maxChars));
        var fits = room.tryAcquire(w.chars());
        if (fits && queue.offer(w)) return;
        Log.warn("connector events: " + queue.size() + " waiting (" + (maxChars - room.availablePermits()) / 1000 + " thousand characters); the reader waits for the handler, busy with '" + busyWith + "' for " + stalledSeconds() + " s");
        if (!fits) room.acquire(w.chars());
        queue.put(w);
    }

    private void run() {
        while (true) {
            JsonObject e;
            try {
                var w = queue.take();
                room.release(w.chars());
                e = w.event();
            } catch (InterruptedException x) {
                return;
            }
            busyWith = Json.str(e, "event");
            busySince = System.nanoTime() | 1;
            try {
                handler.accept(e);
            } catch (Throwable t) {
                failed(t);
            } finally {
                busySince = 0;
            }
        }
    }

    private void failed(Throwable t) {
        try {
            Log.error("event " + busyWith + " failed", t);
        } catch (Throwable ignored) {
        }
    }

    /** How long the event now handled has taken, 0 when none is. */
    public long stalledSeconds() {
        var s = busySince;
        return s == 0 ? 0 : (System.nanoTime() - s) / 1_000_000_000L;
    }

    /** The name of the event now handled (or the last one). */
    public String busyWith() { return busyWith; }

    public int waiting() { return queue.size(); }

    /** Where the handler is now: for the log when it is stuck. */
    public StackTraceElement[] stack() {
        var t = thread;
        return t == null ? new StackTraceElement[0] : t.getStackTrace();
    }
}
