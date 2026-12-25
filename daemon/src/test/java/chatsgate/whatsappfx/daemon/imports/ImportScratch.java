package chatsgate.whatsappfx.daemon.imports;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.daemon.Jobs;
import chatsgate.whatsappfx.daemon.Queries;
import chatsgate.whatsappfx.daemon.timeline.Timeline;
import chatsgate.whatsappfx.wire.DaemonClient;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;

import module java.base;

/**
 * One scratch number in the test home's index, with a backup folder and an attachments folder of its own under {@code dir}, fed
 * the connector's import events for its made-up backup (src/test/resources/import-android.ndjson, written by the reader in Go up to 0.3.16;
 * AndroidBackupTest holds today's reader to it), so the two sides agree on the shape by reading one file.
 */
final class ImportScratch {

    static final long NOW = 1_766_000_000L;

    final String account = "imp" + System.nanoTime();
    final Journal journal = new Journal(account);
    final Database db = IndexDb.open().db();
    final Path backup, mediaRoot;
    final ImportRequest req;
    final ImportTarget target;

    ImportScratch(Path dir, String media) throws IOException {
        backup = Files.createDirectories(dir.resolve(account + "-backup"));
        mediaRoot = Files.createDirectories(dir.resolve(account + "-media"));
        req = new ImportRequest().from(backup.toString()).media(media);
        target = new ImportTarget(account, journal, new Ingest(account, journal, db), db, new Jobs(db, account), mediaRoot, "+15550100009");
    }

    ImportSink feed() throws IOException {
        var sink = new ImportSink(target, req, null);
        for (var e : events()) sink.accept(e);
        sink.flush();
        return sink;
    }

    /** The golden events, the media folder in them made real: each file the backup holds is a four-byte stub. */
    List<JsonObject> events() throws IOException {
        var golden = Path.of("src", "test", "resources", "import-android.ndjson");
        var esc = DaemonClient.GSON.toJson(backup.toString());
        var out = new ArrayList<JsonObject>();
        for (var line : Files.readAllLines(golden, StandardCharsets.UTF_8)) {
            var e = DaemonClient.GSON.fromJson(line.replace("@MEDIA@", esc.substring(1, esc.length() - 1)), JsonObject.class);
            var data = e.getAsJsonObject("data");
            var media = data != null && data.has("media") && data.get("media").isJsonObject() ? data.getAsJsonObject("media") : null;
            if (media != null && media.has("importFrom")) {
                var f = Path.of(media.get("importFrom").getAsString());
                Files.createDirectories(f.getParent());
                Files.writeString(f, "stub");
            }
            out.add(e);
        }
        return out;
    }

    List<Map<String, Object>> view(String chat) {
        return Timeline.view(db, journal, account, chat, Queries.messages(db, account, chat, null, null, 500), NOW);
    }

    Map<String, Long> journalSizes() throws IOException {
        try (var s = Files.list(journal.dir())) {
            return s.collect(Collectors.toMap(p -> p.getFileName().toString(), p -> p.toFile().length()));
        }
    }

    static Map<String, Object> row(List<Map<String, Object>> v, String id) {
        return v.stream().filter(r -> id.equals(r.get("id"))).findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> reactions(Map<String, Object> row) {
        return (List<Map<String, Object>>) row.get("reactions");
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> call(Map<String, Object> row) {
        return (Map<String, Object>) row.get("call");
    }
}
