package chatsgate.whatsappfx.ui.chat;

import module java.base;

/**
 * The downloads behind Show pictures (PRP 0019), with no JavaFX in it so it is tested with a fake {@link PicSource}: {@link #AT_ONCE}
 * pictures at a time on their own threads, results handed back on {@code back} (the FX thread in the app) as a copy of the picture with
 * its file, or with its state "expired" or "failed". Everything but the fetching itself runs on {@code back}.
 */
final class PicRun {

    static final int AT_ONCE = 3;

    final PicSource source;
    final Executor back;
    private final ExecutorService workers = Executors.newFixedThreadPool(AT_ONCE, Thread.ofVirtual().name("wa-show-pictures-", 0).factory());
    private final List<Future<?>> futures = new ArrayList<>();
    private final Set<String> busy = new HashSet<>();
    private volatile int gen;
    /** This run's counts: asked for, shown, no longer on WhatsApp, failed. */
    int total, done, gone, failed;
    /** Why the last run stopped before fetching anything (not connected, turned off for the chat), or null. */
    String stopped;
    Consumer<Pic> got = p -> {};
    Runnable changed = () -> {};

    PicRun(PicSource source, Executor back) {
        this.source = source;
        this.back = back;
    }

    /** A picture Show pictures would fetch: a photo or sticker not on this machine, not known to be gone, not over the size limit. */
    static boolean fetchable(Pic p, long cap) {
        return p != null && p.id() != null && p.still() && p.file() == null && !"expired".equals(p.state()) && !tooBig(p, cap);
    }

    /** Over the attachments limit of Settings (maxAttachmentMb): left for a click, which fetches any size. */
    static boolean tooBig(Pic p, long cap) {
        return cap > 0 && p.size() > cap;
    }

    boolean running() { return !busy.isEmpty(); }

    boolean busy(String id) { return busy.contains(id); }

    /** Fetches these (ones under way already are left alone); a new run starts its counts afresh. */
    void start(String jid, List<Pic> pics) {
        var fresh = pics.stream().filter(p -> !busy.contains(p.id())).toList();
        if (fresh.isEmpty()) return;
        if (!running()) { total = done = gone = failed = 0; stopped = null; futures.clear(); }
        var g = gen;
        fresh.forEach(p -> busy.add(p.id()));
        total += fresh.size();
        var gate = CompletableFuture.supplyAsync(() -> source.stop(jid), workers);
        for (var p : fresh) futures.add(workers.submit(() -> one(p, g, gate)));
        changed.run();
    }

    private void one(Pic p, int g, CompletableFuture<String> gate) {
        String why;
        try { why = gate.join(); } catch (Exception e) { why = "could not check the connection: " + e.getMessage(); }
        if (why != null || g != gen) { var w = why; back.execute(() -> skipped(p, g, w)); return; }
        Path file = null;
        Exception err = null;
        try { file = source.fetch(p); } catch (Exception e) { err = e; }
        var f = file;
        var e = err;
        back.execute(() -> finish(p, g, f, e));
    }

    private void skipped(Pic p, int g, String why) {
        if (!busy.remove(p.id())) return;
        if (g == gen && why != null) { stopped = why; total--; }
        changed.run();
    }

    private void finish(Pic p, int g, Path file, Exception e) {
        var mine = busy.remove(p.id());
        var copy = p.toRecord().toMutable();
        if (file != null) {
            if (mine && g == gen) done++;
            got.accept(copy.file(file.toString()).state(null));
        } else if (mine && g == gen && !(e instanceof InterruptedException)) {
            var expired = e instanceof PicGone;
            if (expired) gone++; else failed++;
            got.accept(copy.state(expired ? "expired" : "failed"));
        }
        if (mine) changed.run();
    }

    /** Stops: nothing more is started, the ones under way are interrupted (a file that arrives anyway is still shown). */
    void cancel() {
        gen++;
        futures.forEach(f -> f.cancel(true));
        futures.clear();
        busy.clear();
        changed.run();
    }

    void close() {
        gen++;
        workers.shutdownNow();
    }
}
