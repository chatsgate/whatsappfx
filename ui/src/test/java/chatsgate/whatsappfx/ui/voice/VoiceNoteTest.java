package chatsgate.whatsappfx.ui.voice;

import org.concentus.OpusDecoder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** PRP 0017: a voice note as Ogg Opus, its length and bars, and the recorder around a FAKE microphone (the real one is never opened). */
class VoiceNoteTest {

    @TempDir
    Path dir;

    static short[] tone(int millis, double hz, double amplitude) {
        var pcm = new short[VoiceEncoder.RATE * millis / 1000];
        for (var i = 0; i < pcm.length; i++) pcm[i] = (short) (amplitude * 32767 * Math.sin(2 * Math.PI * hz * i / VoiceEncoder.RATE));
        return pcm;
    }

    static byte[] encode(short[]... parts) throws Exception {
        var out = new ByteArrayOutputStream();
        var enc = new VoiceEncoder(out);
        for (var p : parts) enc.write(p, p.length);
        enc.finish();
        return out.toByteArray();
    }

    @Test
    void oggCrcIsTheOggOne() {
        assertEquals(0x89A1897F, OggOpus.crc("123456789".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void oggOpusFileIsWellFormed() throws Exception {
        var pcm = tone(2500, 440, 0.5);
        var ogg = new OggPages(encode(pcm));
        var pages = ogg.pages;
        assertTrue(pages.size() >= 4, "head, tags and audio pages: " + pages.size());
        assertTrue(pages.stream().allMatch(OggPages.Page::crcOk), "every checksum right");
        assertEquals(1, pages.stream().map(OggPages.Page::serial).distinct().count());
        for (var i = 0; i < pages.size(); i++) assertEquals(i, pages.get(i).sequence());
        var head = ByteBuffer.wrap(pages.get(0).packets().getFirst()).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(0x02, pages.get(0).flags(), "first page begins the stream");
        assertEquals("OpusHead", new String(pages.get(0).packets().getFirst(), 0, 8, StandardCharsets.US_ASCII));
        assertEquals(1, head.get(9), "mono");
        var preSkip = head.getShort(10);
        assertEquals(312, preSkip, "libopus's pre-skip for 16 kHz voice");
        assertEquals(16000, head.getInt(12));
        assertEquals("OpusTags", new String(pages.get(1).packets().getFirst(), 0, 8, StandardCharsets.US_ASCII));
        var last = pages.getLast();
        assertEquals(0x04, last.flags(), "last page ends the stream");
        assertEquals(preSkip + pcm.length * 3L, last.granule(), "granule trims the padding: exactly 2.5 s");
        assertEquals(125, ogg.audio().size(), "20 ms packets");
    }

    @Test
    void decodesBackToTheSameTone() throws Exception {
        var pcm = tone(2000, 440, 0.5);
        var dec = new OpusDecoder(VoiceEncoder.RATE, 1);
        var out = new short[VoiceEncoder.RATE * 3];
        var n = 0;
        for (var p : new OggPages(encode(pcm)).audio()) n += dec.decode(p, 0, p.length, out, n, VoiceEncoder.FRAME, false);
        assertEquals(pcm.length, n);
        var crossings = 0;
        for (var i = VoiceEncoder.RATE / 2 + 1; i < VoiceEncoder.RATE * 3 / 2; i++) if ((out[i - 1] < 0) != (out[i] < 0)) crossings++;
        assertTrue(Math.abs(crossings - 880) < 20, "a 440 Hz tone has about 880 zero crossings a second: " + crossings);
        assertTrue(VoiceRecorder.rms(Arrays.copyOfRange(out, 8000, 24000)) > 0.5 * VoiceRecorder.rms(Arrays.copyOfRange(pcm, 8000, 24000)), "about as loud");
    }

    @Test
    void waveformFollowsTheLoudness() throws Exception {
        var w = new Waveform();
        for (var part : List.of(tone(1000, 300, 0.02), tone(1000, 300, 0.8), tone(1000, 300, 0.02)))
            for (var i = 0; i < part.length; i += VoiceEncoder.FRAME) w.add(Arrays.copyOfRange(part, i, i + VoiceEncoder.FRAME), VoiceEncoder.FRAME);
        var bars = w.bars();
        assertEquals(64, bars.length);
        assertEquals(100, IntStream.range(0, 64).map(i -> bars[i]).max().orElse(0));
        assertTrue(bars[5] < 10 && bars[32] > 90 && bars[60] < 10, Arrays.toString(bars));
        assertArrayEquals(new byte[64], new Waveform().bars(), "nothing recorded: flat");
    }

    @Test
    void recordsFromTheFakeMicrophoneAndStops() throws Exception {
        var mic = new FakeMic(0.4);
        var rec = VoiceRecorder.start(() -> mic, dir, 60_000);
        waitFor(() -> rec.millis() >= 1500);
        assertTrue(rec.level() > 0.1, "the level is seen while recording: " + rec.level());
        var note = rec.stop();
        assertTrue(mic.closed, "the microphone is closed when recording ends");
        assertTrue(Files.size(note.file()) > 1000, "the file is written");
        assertEquals(64, note.waveform().length);
        assertEquals((note.millis() + 500) / 1000, note.seconds());
        assertTrue(note.millis() >= 1500);
        var ogg = new OggPages(Files.readAllBytes(note.file()));
        assertEquals(312 + note.millis() * 48, ogg.pages.getLast().granule());
    }

    @Test
    void cancelDeletesTheFile() throws Exception {
        var mic = new FakeMic(0.4);
        var rec = VoiceRecorder.start(() -> mic, dir, 60_000);
        waitFor(() -> rec.millis() >= 300);
        rec.cancel();
        assertTrue(mic.closed);
        assertFalse(Files.exists(rec.file()), "nothing kept after a cancel");
    }

    @Test
    void aMicrophoneThatWillNotOpenIsSaidAndLeavesNoFile() throws Exception {
        var rec = VoiceRecorder.start(() -> { throw new IOException("the microphone did not open: no device at all"); }, dir, 60_000);
        waitFor(() -> rec.failure() != null);
        assertTrue(rec.failure().contains("did not open"));
        assertThrows(IOException.class, rec::stop);
        assertFalse(Files.exists(rec.file()));
    }

    @Test
    void stopsByItselfAtTheLimit() throws Exception {
        var mic = new FakeMic(0.4);
        var rec = VoiceRecorder.start(() -> mic, dir, 1200);
        waitFor(rec::full);
        assertTrue(mic.closed, "the microphone closes at the limit");
        var note = rec.stop();
        assertEquals(1200, note.millis());
        assertEquals(1, note.seconds());
    }

    @Test
    void oldLeftoversAreSweptNewOnesKept() throws Exception {
        var old = Files.writeString(dir.resolve("voice-old.ogg"), "x");
        Files.setLastModifiedTime(old, FileTime.fromMillis(System.currentTimeMillis() - 2 * VoiceRecorder.SWEEP_AFTER_MS));
        var fresh = Files.writeString(dir.resolve("voice-fresh.ogg"), "x");
        VoiceRecorder.start(() -> new FakeMic(0), dir, 60_000).cancel();
        assertFalse(Files.exists(old));
        assertTrue(Files.exists(fresh));
    }

    static void waitFor(BooleanSupplier done) throws InterruptedException {
        for (var i = 0; i < 200 && !done.getAsBoolean(); i++) Thread.sleep(25);
        assertTrue(done.getAsBoolean(), "timed out");
    }
}
