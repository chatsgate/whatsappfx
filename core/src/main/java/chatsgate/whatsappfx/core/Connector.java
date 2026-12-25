package chatsgate.whatsappfx.core;

import com.google.gson.JsonObject;
import chatsgate.whatsappfx.wire.DaemonClient;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Go connector as a child process, spoken to in NDJSON over its stdin and stdout.
 *
 * <p>Everything protocol-shaped lives on the far side of this pipe and everything policy-shaped on
 * this side. The cost of that split is this class; the benefit is that a crash in the WhatsApp stack
 * is a restart here rather than a dead JVM with the index open.
 *
 * <p>Nothing that can wait sits on the pipe (PRP 002A): events are handled on their own thread ({@link ConnectorEvents}), requests are
 * written by one writer thread so a caller never blocks on a full pipe, and the readers survive any error, because a reader that ends
 * closes its end of the pipe and the connector dies writing into it (exit 141 on a Mac) or, on Windows, goes on talking to nobody.
 */
public final class Connector {

    private final Path exe;
    private final Supplier<List<String>> command;
    private final Supplier<Map<String, String>> env;
    private final Consumer<Integer> onExit;
    private final String name;
    /** Where the events go; its numbers are in the number's status. */
    public final ConnectorEvents events;

    private final Map<String, CompletableFuture<JsonObject>> pending = new ConcurrentHashMap<>();
    /** Requests waiting for the writer: their id and their line. */
    private final BlockingQueue<String[]> outbox = new LinkedBlockingQueue<>();
    private final AtomicLong seq = new AtomicLong();
    private final AtomicInteger timeouts = new AtomicInteger();
    private final ConnectorLines lines;

    /** Two numbers one after the other stay well inside the 10 seconds of the quit watchdog. */
    private static final int GOODBYE_SECONDS = 3;

    private volatile Process proc;
    private volatile Writer in;
    private volatile long startedAt;
    private Thread writer;

    /**
     * Set while we are the ones killing the child, so the supervisor does not treat a deliberate stop
     * as a crash. Without it, {@code stop()} destroyed the process, the exit watcher reported it as a
     * death, and the restarter started a fresh connector — on the way out of the app, which left the
     * JVM alive with the index already closed and a brand-new child attached to it.
     */
    private volatile boolean stopping;

    /** Registered once. {@code start()} runs again on every restart, and hooks do not un-register. */
    private volatile boolean hookInstalled;

    public Connector(ConnectorConfig cfg, Consumer<JsonObject> onEvent, Consumer<Integer> onExit) {
        this(cfg.exe(), cfg::command, () -> Map.of("WHATSAPPFX_DB_KEY", KeyStore.keyHex()), cfg.accountId(), onEvent, onExit, ConnectorEvents.CAPACITY);
    }

    /** Any child that speaks the protocol: the real connector, or a test's stand-in. {@code exe} may be null. */
    public Connector(Path exe, Supplier<List<String>> command, Supplier<Map<String, String>> env, String name,
                     Consumer<JsonObject> onEvent, Consumer<Integer> onExit, int eventCapacity) {
        this.exe = exe;
        this.command = command;
        this.env = env;
        this.name = name;
        this.onExit = onExit;
        this.events = new ConnectorEvents("wa-events-" + name, onEvent, eventCapacity);
        this.lines = new ConnectorLines(this::reply, events);
    }

    public synchronized void start() throws IOException {
        if (alive()) return;
        if (stopping) throw new IOException("connector is stopping");
        if (chatsgate.whatsappfx.wire.Os.MAC && exe != null) prepareForMac(exe);
        List<String> what;
        try {
            what = command.get();
        } catch (RuntimeException e) {
            throw new IOException(e.getMessage(), e);
        }
        // The session store's key, in this child's environment only. No key, no start: a connector
        // without it would open an empty plain store and ask to pair again.
        Map<String, String> given;
        try {
            given = env.get();
        } catch (RuntimeException e) {
            throw new IOException("session key unavailable: " + e.getMessage(), e);
        }
        Process p;
        if (CobaltConnector.launches(what)) { // all numbers on Java share one process; the key goes with the opening, no other number sees it
            p = SharedJava.open(what.subList(0, 2), name, what.subList(2, what.size()), given.get("WHATSAPPFX_DB_KEY"));
        } else {
            var pb = new ProcessBuilder(what);
            pb.environment().putAll(given);
            p = pb.start();
        }
        in = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
        proc = p;
        startedAt = System.currentTimeMillis();
        if (!hookInstalled) {
            hookInstalled = true;
            Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
            events.start();
            writer = Thread.ofPlatform().daemon().name("wa-connector-in-" + name).start(this::writeLoop);
        }
        // Each thread is given its own process: a restart replaces the field, never what an older thread is reading.
        Thread.ofPlatform().daemon().name("wa-connector-out-" + name).start(() -> lines.readOut(p));
        Thread.ofPlatform().daemon().name("wa-connector-err-" + name).start(() -> lines.readErr(p));
        Thread.ofPlatform().daemon().name("wa-connector-wait-" + name).start(() -> awaitExit(p));
    }

    /**
     * A connector that was downloaded or copied in carries the quarantine flag (Gatekeeper refuses to run it: "cannot be opened because the
     * developer cannot be verified") and may have lost its execute bit. Both are put right, best-effort. Needs a Mac to prove.
     */
    private static void prepareForMac(Path exe) {
        try {
            exe.toFile().setExecutable(true);
            new ProcessBuilder("xattr", "-d", "com.apple.quarantine", exe.toString()).redirectErrorStream(true).start().waitFor(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            Log.warn("connector not prepared for macOS: " + e.getMessage());
        }
    }

    public boolean alive() {
        var p = proc;
        return p != null && p.isAlive();
    }

    /** For good: a stopped connector is not started again. It is asked to end and gets a moment for it: on Windows, ending a process gives it no chance to save. */
    public synchronized void stop() {
        stopping = true;
        var p = proc;
        if (p != null && p.isAlive()) {
            try {
                callAsync("shutdown", null);
                if (p.waitFor(GOODBYE_SECONDS, TimeUnit.SECONDS)) return;
                Log.warn("connector of " + name + " did not end when asked, ended by force");
            } catch (IOException e) {
                // it ended by itself just now
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        kill();
    }

    /** Ends the child that is running; unless we are stopping, its exit is handled as any other, so it is started again. */
    public void kill() {
        var p = proc;
        if (p == null || !p.isAlive()) return;
        try {
            p.destroy();
            if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            p.destroyForcibly();
        }
    }

    public JsonObject call(String cmd, Object args, long timeoutSeconds) throws IOException {
        var f = callAsync(cmd, args);
        try {
            return f.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            timeouts.incrementAndGet();
            f.completeExceptionally(e);
            throw new IOException("connector '" + cmd + "' did not answer in " + timeoutSeconds + " s", e);
        } catch (ExecutionException e) {
            throw new IOException("connector '" + cmd + "': " + e.getCause().getMessage(), e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            f.cancel(false);
            throw new IOException("connector '" + cmd + "': interrupted", e);
        }
    }

    /** Never blocks: the request is written by the writer thread, and the future ends when the answer comes or the connector exits. */
    public CompletableFuture<JsonObject> callAsync(String cmd, Object args) throws IOException {
        if (!alive()) throw new IOException("connector is not running");
        var id = Long.toString(seq.incrementAndGet());
        var future = new CompletableFuture<JsonObject>();
        pending.put(id, future);
        future.whenComplete((r, e) -> pending.remove(id));
        var req = new JsonObject();
        req.addProperty("id", id);
        req.addProperty("cmd", cmd);
        req.add("args", DaemonClient.GSON.toJsonTree(args == null ? Map.of() : args));
        outbox.add(new String[]{id, DaemonClient.GSON.toJson(req)});
        return future;
    }

    private void writeLoop() {
        while (true) {
            String[] next;
            try {
                next = outbox.take();
            } catch (InterruptedException e) {
                return;
            }
            var f = pending.get(next[0]);
            if (f == null) continue; // answered, given up on, or its connector exited before it went out
            try {
                var w = in;
                w.write(next[1]);
                w.write('\n');
                w.flush();
            } catch (Throwable t) {
                f.completeExceptionally(t instanceof IOException ? t : new IOException(t));
            }
        }
    }

    private void reply(JsonObject o, String id) {
        timeouts.set(0);
        var f = pending.get(id);
        if (f != null) f.complete(o);
    }

    private void awaitExit(Process p) {
        try {
            var code = p.waitFor();
            var gone = new IOException("connector exited");
            pending.values().forEach(f -> f.completeExceptionally(gone));
            // A child we killed is not a child that crashed. Reporting it as one restarts it.
            if (!stopping) onExit.accept(code);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Seconds since the running connector was started (or the last one). */
    public long upSeconds() { return startedAt == 0 ? 0 : (System.currentTimeMillis() - startedAt) / 1000; }

    /** Seconds since the connector last wrote a line (an event or an answer), or -1 before the first. */
    public long quietSeconds() { return lines.quietSeconds(); }

    /** Calls in a row that got no answer in their time; an answer resets it. */
    public int timeoutsInARow() { return timeouts.get(); }

    /** Requests written or waiting to be, and not yet answered. */
    public int unanswered() { return pending.size(); }
}
