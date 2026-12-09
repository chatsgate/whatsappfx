package chatsgate.whatsappfx.core;

import com.google.gson.JsonObject;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.function.Consumer;

/**
 * The connector's events, handled one at a time and in order on a thread of their own (PRP 002A). The thread reading the connector's
 * output only reads: a handler that waits (on the index, on the window) no longer stops the pipe, so calls keep getting their answers.
 *
 * <p>The queue is bounded. When it is full the reader waits too, which leaves the connector's messages unacknowledged on WhatsApp's
 * side (they come again) rather than dropped here. A platform thread, so a thread dump shows where a handler waits.
 */
public final class ConnectorEvents {

    public static final int CAPACITY = 2_000;

    private final String name;
    private final Consumer<JsonObject> handler;
    private final BlockingQueue<JsonObject> queue;
    private volatile Thread thread;
    /** System.nanoTime() when the event now handled began, 0 when idle. */
    private volatile long busySince;
    private volatile String busyWith;

    ConnectorEvents(String name, Consumer<JsonObject> handler, int capacity) {
        this.name = name;
        this.handler = handler;
        this.queue = new ArrayBlockingQueue<>(capacity);
    }

    synchronized void start() {
        if (thread == null) thread = Thread.ofPlatform().daemon().name(name).start(this::run);
    }

    /** The reader's side: hands one event over, waiting while the queue is full (said once per wait). */
    void put(JsonObject e) throws InterruptedException {
        if (queue.offer(e)) return;
        Log.warn("connector events: " + queue.size() + " waiting; the reader waits for the handler, busy with '" + busyWith + "' for " + stalledSeconds() + " s");
        queue.put(e);
    }

    private void run() {
        while (true) {
            JsonObject e;
            try {
                e = queue.take();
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
