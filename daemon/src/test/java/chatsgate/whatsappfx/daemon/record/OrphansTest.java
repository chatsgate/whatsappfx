package chatsgate.whatsappfx.daemon.record;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRP 0013, all in a temporary folder (never the real calls folder): a recording a stop left as a WAV (its header still saying no
 * sound, as after a halt) is made compact and filed at start with its call row and the transcript written so far; one finished by
 * hand (its .opus beside the WAV), one with no record, and one written to a moment ago are left exactly as they are.
 */
class OrphansTest {

    static Path stereo(Path wav, double seconds, long minutesAgo) throws IOException {
        var frames = (int) (seconds * StereoWav.RATE);
        var b = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.put(StereoWav.header(0));
        for (var i = 0; i < frames; i++) b.putShort((short) (6000 * Math.sin(i * 0.1))).putShort((short) (6000 * Math.sin(i * 0.13)));
        Files.createDirectories(wav.getParent());
        Files.write(wav, b.array());
        Files.setLastModifiedTime(wav, FileTime.from(Instant.now().minus(Duration.ofMinutes(minutesAgo))));
        return wav;
    }

    static Recording begun(Path folder, Path media, String callId, String contact) {
        var rec = Recordings.begin("default", "c1@s.whatsapp.net", contact, contact, callId, media, "+15550001111");
        Recordings.THIS_RUN.remove(Recordings.key(callId, "c1@s.whatsapp.net")); // a call of an earlier run
        return rec;
    }

    @Test
    void anUnfinishedRecordingIsFiledWithItsTranscriptAndOthersAreLeftAlone() throws Exception {
        var dir = Files.createTempDirectory("orphans");
        var folder = dir.resolve("calls");
        var media = dir.resolve("media-scratch");
        var transcripts = dir.resolve("transcripts");

        var cut = begun(folder, media, "ABCDEF0123456789", "Asha");
        var wav = stereo(folder.resolve(cut.stem() + ".wav"), 3, 5);
        Recordings.save(folder, cut.local(wav.toString()));
        Files.createDirectories(transcripts);
        Files.writeString(transcripts.resolve("2026-12-07-Asha.json"), "{\"callId\":\"ABCDEF0123456789\",\"lines\":[]}");
        Files.writeString(transcripts.resolve("2026-12-07-Asha.md"), "# Call with Asha\n\n**Asha** 00:01.0-00:02.0: hello before the stop\n");

        var byHand = begun(folder, media, "0011223344556677", "Meera");
        var handWav = stereo(folder.resolve(byHand.stem() + ".wav"), 2, 60);
        var handOpus = Files.writeString(folder.resolve(byHand.stem() + ".opus"), "finished by hand");
        Recordings.save(folder, byHand.local(handWav.toString()));
        var handBytes = Files.readAllBytes(handWav);
        var handRecord = Files.readString(folder.resolve(byHand.stem() + ".json"));

        var noRecord = stereo(folder.resolve("20261201_0900_DEADBEEF_call-Nobody.wav"), 1, 60);
        var fresh = begun(folder, media, "99887766554433AA", "Ravi");
        var freshWav = stereo(folder.resolve(fresh.stem() + ".wav"), 1, 0);
        Recordings.save(folder, fresh.local(freshWav.toString()));

        var journal = new CopyOnWriteArrayList<JsonObject>();
        var filed = Orphans.recover(folder, transcripts, true, account -> journal::add);

        assertEquals(List.of(cut.stem()), filed, "only the unfinished one");
        var after = Recordings.read(folder.resolve(cut.stem() + ".json"));
        assertNotNull(after.drive(), "filed on the drive");
        assertTrue(Path.of(after.drive()).startsWith(media.resolve("+15550001111")) && Files.isRegularFile(Path.of(after.drive())), after.drive());
        assertEquals(3.0, after.seconds(), 0.05, "the seconds the file holds, though its header said none");
        assertEquals(1, journal.size(), "its call row");
        assertEquals("call-ABCDEF0123456789-recorded", journal.getFirst().get("id").getAsString());
        assertNotNull(after.driveTranscript(), "the transcript written so far is kept beside it");
        assertTrue(Files.readString(Path.of(after.driveTranscript())).contains("hello before the stop"));
        assertEquals(after.stem() + ".md", Path.of(after.driveTranscript()).getFileName().toString());

        assertArrayEquals(handBytes, Files.readAllBytes(handWav), "the hand-finished WAV is untouched");
        assertEquals("finished by hand", Files.readString(handOpus), "and its .opus");
        assertEquals(handRecord, Files.readString(folder.resolve(byHand.stem() + ".json")), "and its record");
        assertTrue(Files.isRegularFile(noRecord), "a WAV with no record stays");
        assertTrue(Files.isRegularFile(freshWav) && Recordings.read(folder.resolve(fresh.stem() + ".json")).drive() == null, "one written to a moment ago stays");
        assertTrue(Orphans.recover(folder, transcripts, true, account -> journal::add).isEmpty(), "a second start finds nothing more to do");
    }
}
