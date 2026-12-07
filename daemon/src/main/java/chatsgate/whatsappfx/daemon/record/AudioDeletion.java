package chatsgate.whatsappfx.daemon.record;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.JsonObject;

import module java.base;

/**
 * Deleting call audio for privacy, only when asked: the local file (and a WAV left behind) and the drive copy go; the transcripts,
 * here and on the drive, never. The record stays, marked deleted, so the list still shows the call and where its transcript is.
 */
public final class AudioDeletion {

    private AudioDeletion() {}

    /** Recordings whose audio is still there: of one call, older than {@code days}, or all; {@code account} null is every number. */
    public static List<Recording> select(List<Recording> all, String account, String callId, Integer days, boolean everything) {
        var before = days == null ? Long.MAX_VALUE : Instant.now().minus(Duration.ofDays(days)).getEpochSecond();
        return all.stream().filter(r -> !r.deleted())
                .filter(r -> account == null || account.equals(r.account()))
                .filter(r -> everything || (callId != null && callId.equals(r.callId())) || (days != null && r.startedAt() < before))
                .toList();
    }

    public static Map<String, Object> describe(Recording r) {
        var m = new LinkedHashMap<String, Object>();
        m.put("callId", r.callId());
        m.put("account", r.account());
        m.put("contact", r.contact());
        m.put("started", Instant.ofEpochSecond(r.startedAt()).toString());
        m.put("seconds", r.seconds());
        m.put("audio", audioFiles(r).stream().map(Path::toString).toList());
        m.put("transcript", r.transcript());
        m.put("driveTranscript", r.driveTranscript());
        m.put("deleted", r.deleted());
        return m;
    }

    /** The audio files of a recording that exist now: the local copy, a WAV left under calls/, the drive copy. */
    static List<Path> audioFiles(Recording r) {
        var out = new ArrayList<Path>();
        for (var p : new String[]{r.local(), r.drive()}) if (p != null && Files.isRegularFile(Path.of(p))) out.add(Path.of(p));
        return out;
    }

    /** Deletes the audio of {@code r}, saves it marked deleted, and returns the journal row of the recording as it was (to index it again). */
    public static JsonObject delete(Path folder, Recording r) {
        var row = CallFiling.row(r);
        var wav = folder.resolve(r.stem() + ".wav");
        for (var p : Stream.concat(audioFiles(r).stream(), Stream.of(wav)).distinct().toList()) {
            if (p.toString().endsWith(".md")) continue;
            try {
                if (Files.deleteIfExists(p)) Log.info("call audio deleted: " + p.getFileName());
            } catch (IOException e) {
                Log.warn("call audio not deleted: " + p + ": " + e.getMessage());
            }
        }
        synchronized (r) {
            r.local(null).drive(null).deleted(true).deletedAt(Instant.now().getEpochSecond());
            Recordings.save(folder, r);
        }
        return row;
    }

    /** The journal line saying the audio of a call was deleted here and the transcript kept. */
    public static JsonObject deletedRow(Recording r) {
        var call = new JsonObject();
        call.addProperty("callId", r.callId());
        call.addProperty("state", "audiodeleted");
        var d = new JsonObject();
        d.addProperty("source", "recorded");
        d.addProperty("chat", r.chat());
        d.addProperty("fromMe", true);
        d.addProperty("isGroup", false);
        d.addProperty("id", "call-" + r.callId() + "-audiodeleted");
        d.addProperty("ts", r.deletedAt());
        d.addProperty("type", "call");
        d.addProperty("text", "call audio deleted on this PC; the transcript is kept");
        d.add("call", call);
        return d;
    }
}
