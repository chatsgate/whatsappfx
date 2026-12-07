package chatsgate.whatsappfx.daemon.record;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.call.StubCallEngine;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A stub call whose microphone sounds from 1 to 2 s and the other side from 3 to 4 s: recorded as stereo (left the microphone,
 * right the other side), made compact, filed by the attachments' rule in a scratch media root with the transcript beside it, a
 * call row naming the audio, and the privacy deletion removing the audio and never the transcripts.
 */
class CallRecordingTest {

    static Path tone(Path dir, String name, double from, double to) throws IOException {
        var n = 16000 * 6;
        var b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(n * 2);
        for (var i = 0; i < n; i++) b.putShort((short) (i >= from * 16000 && i < to * 16000 ? 8000 * Math.sin(i * 0.2) : 0));
        var f = dir.resolve(name);
        Files.write(f, b.array());
        return f;
    }

    @Test
    void recordedFiledBesideTheTranscriptAndDeletedWithoutIt() throws Exception {
        var dir = Files.createTempDirectory("rec");
        var folder = dir.resolve("calls");
        var media = dir.resolve("media-scratch");
        var session = StubCallEngine.withWavs(tone(dir, "mic.wav", 1, 2), tone(dir, "other.wav", 3, 4), 2).answer("c1@s.whatsapp.net", "ABCDEF0123456789", false);
        var rec = Recordings.begin("default", "c1@s.whatsapp.net", "Asha", "Asha", "ABCDEF0123456789", media, "+15550001111");
        var journal = new CopyOnWriteArrayList<JsonObject>();
        var wav = folder.resolve(rec.stem() + ".wav");
        CallRecorder.attach(session, wav, s -> CallFiling.file(rec, folder, wav, s, true, journal::add));
        for (var i = 0; i < 400 && journal.isEmpty(); i++) Thread.sleep(50);
        assertEquals(CallPhase.ENDED, session.phase());
        assertEquals(1, journal.size(), "one call row");

        assertTrue(rec.stem().matches("\\d{8}_\\d{4}_23456789_call-Asha"), rec.stem());
        var drive = Path.of(rec.drive());
        assertTrue(drive.startsWith(media.resolve("+15550001111")), drive.toString());
        assertEquals(String.valueOf(LocalDate.now().getYear()), drive.getParent().getFileName().toString());
        assertTrue(drive.getParent().getParent().getFileName().toString().startsWith("Asha-"), "the chat's attachment folder");
        assertTrue(Files.isRegularFile(drive) && Files.isRegularFile(Path.of(rec.local())));
        assertFalse(Files.exists(wav) && rec.local().endsWith(".opus"), "the WAV goes once the compact file is made");
        assertTrue(rec.seconds() >= 5.5, "about the length of the files: " + rec.seconds());

        var pcm = decode(drive);
        assertTrue(loud(pcm, 0, 1.2, 1.8) && !loud(pcm, 0, 3.2, 3.8), "left is the microphone (1-2 s)");
        assertTrue(loud(pcm, 1, 3.2, 3.8) && !loud(pcm, 1, 1.2, 1.8), "right is the other side (3-4 s)");

        var row = journal.getFirst();
        assertEquals("call", row.get("type").getAsString());
        assertEquals("call-ABCDEF0123456789-recorded", row.get("id").getAsString());
        assertEquals(rec.drive(), row.getAsJsonObject("call").get("audio").getAsString());

        var md = Files.writeString(dir.resolve("transcript.md"), "# Call with Asha\n");
        Recordings.transcriptSaved(folder, "ABCDEF0123456789", "c1@s.whatsapp.net", md);
        var driveMd = drive.resolveSibling(rec.stem() + ".md");
        assertTrue(Files.isRegularFile(driveMd), "the transcript sits beside the audio, same stem");

        var listed = Recordings.list(folder);
        assertEquals(1, listed.size());
        assertTrue(AudioDeletion.select(listed, null, null, 1, false).isEmpty(), "a call of today is not older than a day");
        var chosen = AudioDeletion.select(listed, null, "ABCDEF0123456789", null, false);
        assertEquals(1, chosen.size());
        AudioDeletion.delete(folder, chosen.getFirst());
        assertFalse(Files.exists(drive), "drive audio deleted");
        assertFalse(Files.exists(Path.of(rec.local())), "local audio deleted");
        assertTrue(Files.isRegularFile(driveMd) && Files.isRegularFile(md), "transcripts stay");
        var after = Recordings.list(folder).getFirst();
        assertTrue(after.deleted() && after.local() == null && after.drive() == null);
        assertEquals(driveMd.toString(), after.driveTranscript());
    }

    /** The file as 16 kHz stereo 16-bit samples, through ffmpeg when it is compact. */
    static short[] decode(Path f) throws Exception {
        byte[] raw;
        if (f.toString().endsWith(".wav")) raw = Arrays.copyOfRange(Files.readAllBytes(f), 44, (int) Files.size(f));
        else {
            var p = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-i", f.toString(), "-f", "s16le", "-ac", "2", "-ar", "16000", "-").start();
            raw = p.getInputStream().readAllBytes();
            assertEquals(0, p.waitFor());
        }
        var s = new short[raw.length / 2];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        return s;
    }

    static boolean loud(short[] stereo, int ch, double from, double to) {
        double sum = 0;
        var n = 0;
        for (var i = (int) (from * 16000); i < (int) (to * 16000) && 2 * i + ch < stereo.length; i++, n++) sum += (double) stereo[2 * i + ch] * stereo[2 * i + ch];
        return n > 0 && Math.sqrt(sum / n) > 1000;
    }
}
