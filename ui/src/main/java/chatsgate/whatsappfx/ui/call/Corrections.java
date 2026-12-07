package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.core.Log;
import com.fasterxml.jackson.databind.ObjectMapper;

import module java.base;

/**
 * The person's corrections of a saved transcript: {@code <stem>.corrections.json} beside it (line id, the corrected text, what the
 * machine heard), and the readable {@code .md} rewritten from the machine's own version with the corrected text in place and the
 * machine's words under it. The machine's record ({@code .json}) is never touched. Writes happen off the FX thread, in order.
 */
final class Corrections {

    static final ObjectMapper JSON = new ObjectMapper();

    final ExecutorService io = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("transcript-corrections").factory());
    List<String> pristine;

    /** Saves {@code lines} (id to corrected text) for the transcript {@code md}; {@code machine} and {@code head} give each line's own text and paragraph start. */
    void save(Path md, Map<String, String> fixed, Map<String, String> machine, Map<String, String> head) {
        var f = new LinkedHashMap<>(fixed);
        var m = new LinkedHashMap<>(machine);
        var h = new LinkedHashMap<>(head);
        io.execute(() -> write(md, f, m, h));
    }

    void write(Path md, Map<String, String> fixed, Map<String, String> machine, Map<String, String> head) {
        try {
            if (pristine == null) pristine = Files.readAllLines(md);
            var out = new ArrayList<String>();
            for (var line : pristine) {
                var id = head.entrySet().stream().filter(e -> fixed.containsKey(e.getKey()) && line.startsWith(e.getValue())).map(Map.Entry::getKey).findFirst();
                if (id.isEmpty()) { out.add(line); continue; }
                var at = line.indexOf(": ", head.get(id.get()).length());
                out.add((at < 0 ? line : line.substring(0, at)) + " · corrected by you: " + fixed.get(id.get()));
                out.add("> heard: " + machine.get(id.get()));
            }
            Files.write(md, out);
            var rows = new ArrayList<Map<String, String>>();
            fixed.forEach((id, text) -> rows.add(Map.of("id", id, "text", text, "heard", machine.getOrDefault(id, ""))));
            var side = md.resolveSibling(md.getFileName().toString().replaceFirst("\\.md$", "") + ".corrections.json");
            if (rows.isEmpty()) Files.deleteIfExists(side);
            else JSON.writerWithDefaultPrettyPrinter().writeValue(side.toFile(), Map.of("transcript", md.getFileName().toString(), "corrections", rows));
        } catch (IOException e) {
            Log.warn("transcript corrections not saved: " + e.getMessage());
        }
    }

    /** How the saved transcript starts the paragraph of a line: who, then minutes:seconds from the first sound of the call. */
    static String head(String speaker, double start) {
        var tenths = Math.round(Math.max(0, start) * 10);
        return "**" + speaker + "** " + String.format(Locale.ROOT, "%02d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10) + "-";
    }
}
