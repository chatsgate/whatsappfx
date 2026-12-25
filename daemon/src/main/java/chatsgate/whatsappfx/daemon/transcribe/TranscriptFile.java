package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.wire.PatientMove;
import com.fasterxml.jackson.databind.ObjectMapper;

import module java.base;

/**
 * The saved transcript of a call, {@code <date>-<contact>.md} (then -2, -3 ...): one paragraph per line in the order spoken, who and
 * when (minutes:seconds from the first sound of the call), whether it was enhanced and whether both spoke at once; under an enhanced
 * line the live engine's text, so both are kept. Beside it, {@code .json}: the same lines with their ids, the machine record that a
 * person's corrections can later refer to (kept apart from it).
 */
final class TranscriptFile {

    static final ObjectMapper JSON = new ObjectMapper();

    private TranscriptFile() {}

    static Path write(Path folder, String contact, String callId, String engines, List<TranscriptLine> lines) throws IOException {
        return write(folder, stem(folder, contact), contact, callId, engines, lines);
    }

    /** The first free name of today for this contact: {@code <date>-<contact>}, then -2, -3 ... */
    static String stem(Path folder, String contact) {
        var safe = contact.replaceAll("[^\\p{L}\\p{N}+_-]+", "_");
        var date = LocalDate.now();
        var stem = date + "-" + safe;
        for (var n = 2; Files.exists(folder.resolve(stem + ".md")); n++) stem = date + "-" + safe + "-" + n;
        return stem;
    }

    /**
     * Writes (or writes again) {@code <stem>.md} and {@code <stem>.json}, each through a temporary file moved into place, so a stop
     * in the middle leaves the previous whole file and never half of one. Called as the call goes (PRP 0013) and once at its end.
     */
    static Path write(Path folder, String stem, String contact, String callId, String engines, List<TranscriptLine> lines) throws IOException {
        Files.createDirectories(folder);
        var date = LocalDate.now();
        var out = new ArrayList<String>();
        out.add("# Call with " + contact + ", " + date);
        out.add("");
        out.add("Call " + callId + ". Transcribed by " + engines + ". Times are minutes:seconds from the first sound of the call. \"enhanced\": the text of the second pass; the live text follows it. \"second pass differed\": the live text was kept and the other one follows. \"overlap\": both spoke at the same time.");
        out.add("");
        for (var l : lines) {
            var marks = (l.state() == LineState.ENHANCED ? " · enhanced" : "") + (l.alternative() != null ? " · second pass differed" : "") + (l.overlap() ? " · overlap" : "");
            out.add("**" + l.speaker() + "** " + stamp(l.start()) + "-" + stamp(l.end()) + marks + ": " + l.text());
            if (l.state() == LineState.ENHANCED) out.add("> live (" + l.engine() + "): " + l.original());
            if (l.alternative() != null) out.add("> not used (" + l.enhancer() + "): " + l.alternative());
            out.add("");
        }
        var md = folder.resolve(stem + ".md");
        var record = new LinkedHashMap<String, Object>();
        record.put("callId", callId);
        record.put("contact", contact);
        record.put("engines", engines);
        record.put("lines", lines);
        var json = folder.resolve(stem + ".json");
        var tmpJson = json.resolveSibling(json.getFileName() + ".tmp");
        JSON.writerWithDefaultPrettyPrinter().writeValue(tmpJson.toFile(), record);
        place(tmpJson, json);
        place(Files.write(md.resolveSibling(md.getFileName() + ".tmp"), out), md);
        return md;
    }

    static void place(Path tmp, Path target) throws IOException {
        try {
            PatientMove.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            PatientMove.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static String stamp(double sec) {
        var tenths = Math.round(Math.max(0, sec) * 10);
        return String.format(Locale.ROOT, "%02d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10);
    }
}
