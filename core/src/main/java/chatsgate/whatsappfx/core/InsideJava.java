package chatsgate.whatsappfx.core;

import module java.base;

/**
 * The connector (connector-cobalt) in the app's own JVM. To {@link SharedJava} it looks like a process. It is started once and stays: it cannot be ended
 * by force, so a number that does not close is waited for before it is opened again.
 */
final class InsideJava extends Process {
    /** The connector's work for all numbers, until the app's lines end. */
    interface Work { void run(InputStream asks, PrintStream says, PrintStream log) throws Exception; }

    static volatile Work work = chatsgate.whatsappfx.cobalt.Main::inside; // a test puts its own here

    private final BytePipe asks = new BytePipe(), says = new BytePipe(), log = new BytePipe();
    private final CompletableFuture<Integer> end = new CompletableFuture<>();

    InsideJava() {
        Thread.ofPlatform().daemon().name("cobalt").start(() -> {
            var code = 1;
            try {
                work.run(asks.in, new PrintStream(says.out, true, StandardCharsets.UTF_8), new PrintStream(log.out, true, StandardCharsets.UTF_8));
                code = 0;
            } catch (Throwable error) {
                Log.error("the connector inside the app ended", error);
            }
            says.end();
            log.end();
            end.complete(code);
        });
    }

    @Override public OutputStream getOutputStream() { return asks.out; }
    @Override public InputStream getInputStream() { return says.in; }
    @Override public InputStream getErrorStream() { return log.in; }
    @Override public boolean isAlive() { return !end.isDone(); }
    @Override public long pid() { return ProcessHandle.current().pid(); }
    @Override public int waitFor() throws InterruptedException {
        try {
            return end.get();
        } catch (ExecutionException never) {
            return 1;
        }
    }

    @Override
    public int exitValue() {
        if (!end.isDone()) throw new IllegalThreadStateException("the connector is running");
        return end.join();
    }

    @Override public void destroy() { asks.end(); }
}
