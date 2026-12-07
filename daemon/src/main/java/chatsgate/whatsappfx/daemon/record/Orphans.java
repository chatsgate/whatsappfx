package chatsgate.whatsappfx.daemon.record;

import chatsgate.whatsappfx.core.Log;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.gson.JsonObject;

import module java.base;

/**
 * Recordings a stop left unfinished (PRP 0013): a {@code <stem>.wav} under calls/ with no compact {@code <stem>.opus} beside it and a
 * record that was never filed. Each gets the sizes in its header put right, is made compact and filed on the drive as a finished call
 * would have been, with the call row in its chat, and the transcript saved so far for that call beside it. Left alone: a WAV whose
 * .opus is there (it was finished, by hand or otherwise), a WAV written to in the last half minute, one of a call of this run, and
 * one without a record (nothing says which chat it belongs to); those are only named in the log.
 */
public final class Orphans {

    static final long QUIET_MS = 30_000;

    private Orphans() {}

    /** Returns the stems filed. {@code journalOf} gives the journal of a number by its account key. */
    public static List<String> recover(Path folder, Path transcripts, boolean keepLocal, Function<String, Consumer<JsonObject>> journalOf) {
        if (!Files.isDirectory(folder)) return List.of();
        List<Path> wavs;
        try (var s = Files.list(folder)) {
            wavs = s.filter(p -> p.getFileName().toString().endsWith(".wav")).sorted().toList();
        } catch (IOException e) {
            Log.warn("call recordings not looked at: " + e.getMessage());
            return List.of();
        }
        var filed = new ArrayList<String>();
        for (var wav : wavs) {
            var stem = wav.getFileName().toString().replaceFirst("\\.wav$", "");
            var why = skip(folder, wav, stem);
            if (why != null) { Log.info("call recording " + stem + " left as it is: " + why); continue; }
            var rec = Recordings.read(folder.resolve(stem + ".json"));
            try {
                var seconds = mend(wav);
                CallFiling.file(rec, folder, wav, seconds, keepLocal, journalOf.apply(rec.account()));
                var md = transcript(transcripts, rec.callId());
                if (md != null && rec.transcript() == null) Recordings.fileTranscript(folder, rec, md);
                filed.add(stem);
            } catch (IOException | RuntimeException e) {
                Log.warn("unfinished call recording " + stem + " not filed: " + e);
            }
        }
        return filed;
    }

    /** Why this WAV is not one to finish, or null when it is. */
    static String skip(Path folder, Path wav, String stem) {
        if (Files.exists(folder.resolve(stem + ".opus"))) return "its .opus is there";
        if (!Files.isRegularFile(folder.resolve(stem + ".json"))) return "no record says which chat it belongs to";
        try {
            if (System.currentTimeMillis() - Files.getLastModifiedTime(wav).toMillis() < QUIET_MS) return "written to in the last half minute";
        } catch (IOException e) {
            return e.getMessage();
        }
        if (Recordings.THIS_RUN.values().stream().anyMatch(r -> stem.equals(r.stem()))) return "a call of this run";
        var rec = Recordings.read(folder.resolve(stem + ".json"));
        if (rec == null) return "its record cannot be read";
        if (rec.deleted() || rec.drive() != null) return "already filed";
        return null;
    }

    /** The header's sizes from the file's length (a stop leaves them up to five seconds behind); the seconds it holds. */
    static double mend(Path wav) throws IOException {
        try (var ch = FileChannel.open(wav, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            var data = Math.max(0, ch.size() - 44);
            data -= data % 4;
            ch.write(StereoWav.header(data), 0);
            ch.force(true);
            return data / 4.0 / StereoWav.RATE;
        }
    }

    /** The transcript saved for this call (its .json names the call), as the .md beside it; null when there is none. */
    static Path transcript(Path transcripts, String callId) {
        if (callId == null || !Files.isDirectory(transcripts)) return null;
        try (var s = Files.list(transcripts)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".json")).filter(p -> callId.equals(callIdOf(p)))
                    .map(p -> p.resolveSibling(p.getFileName().toString().replaceFirst("\\.json$", ".md"))).filter(Files::isRegularFile).findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    static String callIdOf(Path json) {
        try {
            JsonNode n = Recordings.JSON.readTree(json.toFile());
            return n.path("callId").asText(null);
        } catch (IOException e) {
            return null;
        }
    }
}
