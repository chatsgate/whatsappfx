package chatsgate.whatsappfx.daemon.record;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.JsonObject;

import module java.base;

/**
 * After a recorded call: the WAV made compact with ffmpeg (Opus, stereo; the WAV itself is kept when ffmpeg is missing or fails),
 * a copy filed on the drive next to the chat's attachments, the record saved, and a call row in the chat's journal naming the audio,
 * so the chat window can open it. The local copy goes only when the settings say so and the drive copy is in place.
 */
public final class CallFiling {

    private CallFiling() {}

    public static void file(Recording rec, Path folder, Path wav, double seconds, boolean keepLocal, Consumer<JsonObject> journal) {
        if (seconds < 0.5) {
            try { Files.deleteIfExists(wav); } catch (IOException ignored) { }
            if (rec.transcript() == null) try { Files.deleteIfExists(folder.resolve(rec.stem() + ".json")); } catch (IOException ignored) { }
            Log.info("call " + rec.callId() + ": no sound, nothing recorded");
            return;
        }
        var local = wav;
        var type = "audio/wav";
        var opus = folder.resolve(rec.stem() + ".opus");
        if (transcode(wav, opus)) {
            local = opus;
            type = "audio/ogg";
            try { Files.delete(wav); } catch (IOException e) { Log.warn("call recording WAV not removed: " + e.getMessage()); }
        }
        synchronized (rec) {
            rec.seconds(Math.round(seconds * 10) / 10.0).audioType(type).local(local.toString());
            var drive = Path.of(rec.driveDir()).resolve(rec.stem() + (type.equals("audio/ogg") ? ".opus" : ".wav"));
            try {
                Files.createDirectories(drive.getParent());
                Files.copy(local, drive, StandardCopyOption.REPLACE_EXISTING);
                rec.drive(drive.toString());
            } catch (IOException e) {
                Log.warn("call recording not filed on the drive (kept here): " + e.getMessage());
            }
            if (!keepLocal && rec.drive() != null) {
                try {
                    Files.delete(local);
                    rec.local(null);
                } catch (IOException e) {
                    Log.warn("local call recording not removed: " + e.getMessage());
                }
            }
            Recordings.save(folder, rec);
        }
        journal.accept(row(rec));
        Log.info("call " + rec.callId() + " recorded: " + rec.seconds() + " s, " + Path.of(rec.drive() != null ? rec.drive() : rec.local()).getFileName());
    }

    /** False when there is no ffmpeg on the PATH or it failed; the reason is logged. */
    static boolean transcode(Path wav, Path out) {
        try {
            var p = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", wav.toString(),
                    "-ac", "2", "-c:a", "libopus", "-b:a", "32k", "-application", "voip", out.toString()).redirectErrorStream(true).start();
            var said = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                Log.warn("ffmpeg took too long; the call stays a WAV");
                return false;
            }
            if (p.exitValue() == 0 && Files.isRegularFile(out) && Files.size(out) > 0) return true;
            Log.warn("ffmpeg failed (" + p.exitValue() + "): " + said.lines().reduce((a, b) -> b).orElse("") + "; the call stays a WAV");
            return false;
        } catch (IOException e) {
            Log.info("no ffmpeg on the PATH; the call stays a WAV");
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** The journal line of the recording: a call row, its {@code call.audio} the filed file. */
    public static JsonObject row(Recording rec) {
        var call = new JsonObject();
        call.addProperty("callId", rec.callId());
        call.addProperty("state", "recorded");
        call.addProperty("audio", rec.drive() != null ? rec.drive() : rec.local());
        if (rec.local() != null) call.addProperty("localAudio", rec.local());
        call.addProperty("audioType", rec.audioType());
        call.addProperty("seconds", rec.seconds());
        var d = new JsonObject();
        d.addProperty("source", "recorded");
        d.addProperty("chat", rec.chat());
        d.addProperty("fromMe", true);
        d.addProperty("isGroup", false);
        d.addProperty("id", "call-" + rec.callId() + "-recorded");
        d.addProperty("ts", rec.startedAt());
        d.addProperty("type", "call");
        d.addProperty("text", "call recorded on this PC, " + (int) rec.seconds() / 60 + ":" + String.format(Locale.ROOT, "%02d", (int) rec.seconds() % 60));
        d.add("call", call);
        return d;
    }
}
