package chatsgate.whatsappfx.daemon.imports;

import chatsgate.whatsappfx.core.ConnectorConfig;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.DaemonClient;
import com.google.gson.JsonObject;

import module java.base;

/**
 * The connector run as a one-off reader of the backup ({@code wa-connector import-android}): it reads the database and prints the
 * same events a live connector prints. It needs no session store and no key, and it makes no network connection.
 */
final class ImportReader {

    private ImportReader() {}

    static List<String> command(ImportRequest r) {
        var c = new ArrayList<>(List.of(ConnectorConfig.locateExe().toString(), "import-android", "--from", r.from()));
        if (r.since() != null && !r.since().isBlank()) c.addAll(List.of("--since", r.since()));
        if (r.number() != null && !r.number().isBlank()) c.addAll(List.of("--number", r.number()));
        return c;
    }

    /** Every event line to {@code each}, in order; the reader's exit code. A failure in {@code each} stops the reader. */
    static int read(List<String> command, Consumer<JsonObject> each) throws Exception {
        var p = new ProcessBuilder(command).start();
        Thread.ofVirtual().name("wa-import-err").start(() -> {
            try (var err = p.errorReader(StandardCharsets.UTF_8)) {
                err.lines().forEach(l -> Log.info("[import] " + l));
            } catch (IOException ignored) { }
        });
        try (var out = p.inputReader(StandardCharsets.UTF_8)) {
            String line;
            while ((line = out.readLine()) != null) {
                if (!line.isBlank()) each.accept(DaemonClient.GSON.fromJson(line, JsonObject.class));
            }
            return p.waitFor();
        } finally {
            if (p.isAlive()) p.destroyForcibly();
        }
    }
}
