package chatsgate.whatsappfx.daemon.imports;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.core.model.WaMessage;
import chatsgate.whatsappfx.wire.DaemonClient;
import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.num;
import static chatsgate.whatsappfx.core.Json.obj;
import static chatsgate.whatsappfx.core.Json.str;
import static datapotter.arcadedbhelper.Upsert.upsert;

/**
 * The reader's events filed like a history sync, a chat at a time: the lines that are new go into the chat's journal in one
 * write, then every row of the batch is indexed in one transaction with its attachment filed. Nothing is announced, nothing is
 * counted unread, nothing is fetched: this is history, and the rows say so ({@code source} "import").
 */
final class ImportSink {

    static final int BATCH = 250;

    private final ImportTarget t;
    private final ImportRequest req;
    private final String job;
    private final Map<String, String> names = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final List<JsonObject> batch = new ArrayList<>();
    final Map<String, Long> counts = new TreeMap<>();
    JsonObject meta, reader;
    String error;
    private String chat;
    private long rows, bytes;

    ImportSink(ImportTarget t, ImportRequest req, String job) {
        this.t = t;
        this.req = req;
        this.job = job;
    }

    void accept(JsonObject evt) {
        var data = obj(evt, "data");
        switch (String.valueOf(str(evt, "event"))) {
            case "import.meta" -> {
                meta = data;
                var n = num(data, "messages");
                if (job != null) t.jobs.setTotal(job, (n == null ? 0 : n) + 1);
            }
            case "import.progress" -> progress(num(data, "rows"));
            case "contact" -> {
                count("contacts", 1);
                if (!req.dryRun()) t.ingest.contact(data);
            }
            case "chat" -> {
                flush();
                count("chats", 1);
                var name = str(data, "name");
                if (name != null) names.putIfAbsent(str(data, "jid"), name);
                if (!req.dryRun()) t.ingest.chat(data);
            }
            case "message" -> message(data);
            case "import.done" -> {
                flush();
                reader = data;
            }
            case "import.error" -> error = str(data, "error");
            default -> { }
        }
    }

    private void message(JsonObject d) {
        var c = str(d, "chat");
        if (c == null || str(d, "id") == null) {
            count("unaddressed", 1);
            return;
        }
        if (!c.equals(chat)) {
            flush();
            chat = c;
            seen.clear();
        }
        if (!seen.add(str(d, "id"))) count("sameIdTwiceInAChat", 1);
        batch.add(d);
        if (batch.size() >= BATCH) flush();
    }

    void flush() {
        if (batch.isEmpty()) return;
        var list = List.copyOf(batch);
        batch.clear();
        count("messages", list.size());
        if (req.dryRun()) {
            list.forEach(d -> { if (obj(d, "media") != null && str(obj(d, "media"), "importFrom") != null) count("mediaInBackup", 1); });
            return;
        }
        var offsets = journal(list);
        var files = files(list);
        t.db.transaction(() -> {
            for (var i = 0; i < list.size(); i++) {
                t.ingest.indexRow(list.get(i), offsets[i]);
                var f = files.get(i);
                if (f != null) mark(list.get(i), f);
            }
        });
    }

    /** New lines into the chat's journal in one write; a message already there keeps its line. */
    private long[] journal(List<JsonObject> list) {
        var offsets = new long[list.size()];
        var lines = new ArrayList<String>();
        var at = new ArrayList<Integer>();
        for (var i = 0; i < list.size(); i++) {
            var known = t.ingest.offsetOf(chat, str(list.get(i), "id"));
            if (known != null) {
                offsets[i] = known;
                count("alreadyImported", 1);
            } else {
                lines.add(DaemonClient.GSON.toJson(list.get(i)));
                at.add(i);
            }
        }
        try {
            var got = t.journal.appendAll(chat, lines);
            for (var k = 0; k < got.size(); k++) offsets[at.get(k)] = got.get(k);
        } catch (IOException e) {
            throw new UncheckedIOException("journal of " + chat + " not written", e);
        }
        return offsets;
    }

    private List<ImportedFile> files(List<JsonObject> list) {
        var out = new ArrayList<ImportedFile>(list.size());
        for (var d : list) {
            ImportedFile f = null;
            try {
                f = ImportMedia.place(t, req.media(), d, names.get(chat));
                if (f != null) {
                    count("mediaFiled", 1);
                    bytes += f.copied();
                }
            } catch (IOException e) {
                count("mediaFailed", 1);
                Log.warn("import: attachment of " + str(d, "id") + " not filed: " + e.getMessage());
            }
            out.add(f);
        }
        return out;
    }

    private void mark(JsonObject d, ImportedFile f) {
        var u = upsert(t.db, WaMessage.TYPEDEF).key(WaMessage.$key, WaMessage.keyOf(t.account, chat, str(d, "id")))
                .set(WaMessage.$mediaState, "done")
                .set(WaMessage.$localPath, f.path());
        if (f.sha256() != null) u.set(WaMessage.$localSha256, f.sha256());
        u.save();
    }

    private void progress(Long read) {
        if (read == null || job == null || read <= rows) return;
        t.jobs.advance(job, "done", read - rows, bytes);
        rows = read;
        bytes = 0;
    }

    /** Rows of the backup read so far. */
    long rows() {
        return rows;
    }

    void count(String what, long n) {
        counts.merge(what, n, Long::sum);
    }

    /** What the import read and what it wrote, for the job's note. */
    String summary(long seconds) {
        var m = new LinkedHashMap<String, Object>();
        m.put("dryRun", req.dryRun());
        m.put("media", req.media());
        m.put("seconds", seconds);
        if (meta != null) m.put("backup", meta);
        m.put("written", counts);
        if (reader != null) m.put("read", reader.get("counts"));
        if (error != null) m.put("error", error);
        return DaemonClient.GSON.toJson(m);
    }
}
