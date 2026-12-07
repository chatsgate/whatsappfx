package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The WAV stand-ins for the sound card: what the speaker records reads back the same, the microphone loops at a real one's pace, no
 * device opens; and only ever for a call between this app's own numbers.
 */
class WavDevicesTest {

    static final String ME = "15550001111@s.whatsapp.net", MY_OTHER_LID = "99990002222@lid", STRANGER = "15550009999@s.whatsapp.net";
    static final OwnNumbers OWN = new OwnNumbers(() -> List.of("15550001111:36@s.whatsapp.net", "99990002222:36@lid"));

    @TempDir Path dir;

    SoundDevices wavs(FakeDevices real) {
        return WavDevices.of(dir.resolve("mic-{account}.wav").toString(), dir.resolve("spk-{account}-{callid}.wav").toString(), "acc", OWN, real);
    }

    @Test
    void speakerRecordsAWavTheMicrophonePlaysBack() throws Exception {
        var never = new FakeDevices();
        never.failMicrophone = true;
        var devices = wavs(never);
        try (var spk = devices.speaker("C1", MY_OTHER_LID)) {
            spk.frame(FakeDevices.frame((short) 1234));
            spk.frame(FakeDevices.frame((short) -77));
        }
        var rec = dir.resolve("spk-acc-C1.wav");
        Files.copy(rec, dir.resolve("mic-acc.wav"));
        var back = new WavFrames(rec).samples;
        assertEquals(2 * PcmTap.FRAME_SAMPLES, back.length);
        assertEquals(1234, back[0]);
        assertEquals(-77, back[back.length - 1]);

        var f = new byte[CallAudio.FRAME_BYTES];
        var t0 = System.nanoTime();
        try (var mic = devices.microphone("C1", ME)) {
            mic.frame(f);
            assertEquals(1234, FakeDevices.first(f));
            mic.frame(f);
            assertEquals(-77, FakeDevices.first(f));
            mic.frame(f);
            assertEquals(0, FakeDevices.first(f), "a pause after each round");
        }
        assertTrue(System.nanoTime() - t0 >= 110_000_000L, "paced like a microphone: 60 ms a frame");
        assertEquals(0, never.micOpened.get(), "no real microphone with WAV files set");
        assertTrue(devices.describe(ME).contains("microphone file"));
    }

    @Test
    void aCallWithAnyoneElseGetsTheRealDevicesWhateverTheSettingsSay() throws Exception {
        Files.write(dir.resolve("mic-acc.wav"), new byte[0]);
        var real = new FakeDevices();
        var devices = wavs(real);
        for (var peer : Arrays.asList(STRANGER, null, "120363000000000001@g.us")) {
            devices.microphone("C2", peer).close();
            devices.speaker("C2", peer).close();
        }
        assertEquals(3, real.micOpened.get(), "the real microphone, every time");
        assertEquals(3, real.speakerOpened.get(), "the real speaker, every time");
        assertFalse(Files.exists(dir.resolve("spk-acc-C2.wav")), "nothing of the other side written to the test file");
        assertFalse(devices.describe(STRANGER).contains("file"), devices.describe(STRANGER));
    }

    @Test
    void blankPatternsAreTheRealDevices() {
        var real = new FakeDevices();
        assertSame(real, WavDevices.of("", "", "acc", OWN, real));
    }
}
