package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.DaemonClient;
import com.google.gson.JsonObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;

/**
 * Once per number: group messages of which the journal has only the sender's key, while the index has the words (up to 0.3.11, see
 * {@link Ingest#rescue}), are written into the journal. Until then a rebuilt index would have lost them.
 */
final class JournalRescue {

    static final String DONE = "group-keys-rescued";

    private JournalRescue() {}

    static void once(Hub hub) {
        var done = hub.journal.dir().resolveSibling(DONE);
        if (Files.exists(done)) return;
        try {
            var n = run(hub.journal.dir(), hub.ingest);
            Files.writeString(done, Instant.now() + " " + n + "\n");
            if (n > 0) Log.info("journal: " + n + " group messages saved into it that only the index had");
        } catch (IOException | RuntimeException e) {
            Log.warn("journal not looked through, again at the next start: " + e.getMessage());
        }
    }

    static int run(Path dir, Ingest ingest) throws IOException {
        var n = 0;
        try (var files = Files.list(dir)) {
            for (var f : files.filter(p -> p.getFileName().toString().endsWith(".ndjson")).sorted().toList()) {
                for (var e : keyLines(f).entrySet()) if (ingest.rescue(e.getValue(), e.getKey())) n++;
            }
        }
        return n;
    }

    /** The lines with only a key, by their offset; read to the end before anything is appended to the same file. */
    private static LinkedHashMap<Long, JsonObject> keyLines(Path f) throws IOException {
        var out = new LinkedHashMap<Long, JsonObject>();
        try (var in = new BufferedInputStream(Files.newInputStream(f), 1 << 16)) {
            var line = new ByteArrayOutputStream(4096);
            long at = 0, start = 0;
            for (int b; (b = in.read()) != -1; at++) {
                if (b != '\n') { line.write(b); continue; }
                var s = line.toString(StandardCharsets.UTF_8);
                line.reset();
                if (s.contains("senderKeyDistributionMessage")) {
                    try {
                        var o = DaemonClient.GSON.fromJson(s, JsonObject.class);
                        if (Ingest.keyOnly(o)) out.put(start, o);
                    } catch (RuntimeException e) {
                        Log.warn("journal line not readable in " + f.getFileName() + " at " + start);
                    }
                }
                start = at + 1;
            }
        }
        return out;
    }
}
