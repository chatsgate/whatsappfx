package chatsgate.whatsappfx.daemon.imports;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Hub;

import module java.base;

/**
 * {@code whatsappcli import-backup}: a phone's WhatsApp backup read into one number of this app as a job, its messages with their
 * original ids, times, senders, replies, reactions, edits and deletes, its attachments filed like any other.
 *
 * <p>Meant for an imported archive ({@code account-add --archive}), a number that is never linked, so another phone's history
 * never mixes with a linked number's. Into a linked number only when asked ({@code --into-linked}): right for a backup of that same
 * number, whose messages a history sync already filed keep their lines.
 */
public final class BackupImport {

    private static final Set<String> RUNNING = ConcurrentHashMap.newKeySet();

    private BackupImport() {}

    public static Map<String, Object> start(Hub hub, ImportRequest req) {
        check(hub, req);
        if (!RUNNING.add(hub.account)) throw new IllegalStateException("an import into '" + hub.title() + "' is already running: see 'whatsappcli jobs'");
        var job = hub.jobs.create("import", req.from() + (req.dryRun() ? " (dry run)" : " media=" + req.media()), 0);
        Thread.ofVirtual().name("wa-import").start(() -> {
            try {
                run(ImportTarget.of(hub), req, job);
            } finally {
                RUNNING.remove(hub.account);
            }
        });
        var out = new LinkedHashMap<String, Object>();
        out.put("job", job);
        out.put("account", hub.account);
        out.put("from", req.from());
        out.put("media", req.media());
        out.put("dryRun", req.dryRun());
        out.put("next", "whatsappcli job " + job + " --wait");
        return out;
    }

    static void check(Hub hub, ImportRequest req) {
        if (!hub.archive() && !req.intoLinked())
            throw new IllegalArgumentException("'" + hub.title() + "' is a number linked to WhatsApp, and a backup of another phone imported into it would mix two"
                    + " histories. Add an archive for the backup (whatsappcli account-add --archive --title <name> --number <digits>) and import into that,"
                    + " or say --into-linked when the backup is of this same number.");
        if (!ImportMedia.MODES.contains(req.media())) throw new IllegalArgumentException("--media is copy, link or none");
        if (req.from() == null || !Files.exists(Path.of(req.from()))) throw new IllegalArgumentException("no such file or folder: " + req.from());
        if (req.number() == null && hub.archive()) req.number(hub.ownUser());
    }

    /** The whole import, on this thread: the reader's events into the sink, then the job's outcome. */
    static void run(ImportTarget t, ImportRequest req, String job) {
        var started = System.nanoTime();
        var sink = new ImportSink(t, req, job);
        String error = null;
        try {
            var code = ImportReader.read(ImportReader.command(req), sink::accept);
            sink.flush();
            if (code != 0 || sink.error != null) error = sink.error != null ? sink.error : "the backup reader stopped with code " + code;
        } catch (Exception e) {
            error = String.valueOf(e.getMessage());
            Log.error("import into " + t.account + " failed", e);
        }
        var seconds = (System.nanoTime() - started) / 1_000_000_000L;
        sink.error = error;
        Log.info("import into " + t.account + (error == null ? " done" : " failed") + " in " + seconds + " s: " + sink.counts);
        try {
            // the total was the backup's row count plus one, so the job could not finish itself before its note was written
            if (error == null) t.jobs.setTotal(job, sink.rows());
            t.jobs.note(job, sink.summary(seconds));
            t.jobs.finish(job, error);
        } catch (RuntimeException e) {
            // the app stopping under an import closes the index first; the next start marks the job interrupted, and a re-run finishes it
            Log.warn("import into " + t.account + ": its job could not be closed: " + e.getMessage());
        }
    }
}
