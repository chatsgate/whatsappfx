package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The quiet test: nothing of the PC's sound is touched for a call between own numbers, everything as always for anyone else. */
class QuietTestTest {

    static final String ME = WavDevicesTest.ME, STRANGER = WavDevicesTest.STRANGER;

    @TempDir Path dir;
    final FakeDevices real = new FakeDevices();
    final AtomicBoolean quiet = new AtomicBoolean(true);

    SoundDevices devices(String mic, String speaker) { return WavDevices.of(mic, speaker, "acc", WavDevicesTest.OWN, real, quiet::get); }

    @Test
    void anOwnCallOpensNoDeviceAndGivesSilenceAtAMicrophonesPace() throws Exception {
        var d = devices("", "");
        var f = FakeDevices.frame((short) 99);
        var t0 = System.nanoTime();
        try (var mic = d.microphone("Q1", ME); var spk = d.speaker("Q1", ME)) {
            for (var i = 0; i < 3; i++) mic.frame(f);
            assertEquals(0, FakeDevices.first(f));
            spk.frame(f);
            assertNull(mic.notice());
            assertTrue(mic.test() && spk.test());
        }
        assertTrue(System.nanoTime() - t0 >= 110_000_000L);
        assertEquals(0, real.micOpened.get() + real.speakerOpened.get());
        assertEquals("microphone none (quiet test), speaker none (quiet test)", d.describe(ME));
    }

    @Test
    void aStrangerAndTheTestSwitchedOffGetTheRealDevices() throws Exception {
        var d = devices("", "");
        for (var peer : Arrays.asList(STRANGER, null)) {
            d.microphone("Q2", peer).close();
            d.speaker("Q2", peer).close();
        }
        assertEquals(2, real.micOpened.get());
        assertEquals(2, real.speakerOpened.get());
        assertEquals("fake devices", d.describe(STRANGER));
        quiet.set(false);
        d.microphone("Q3", ME).close();
        assertEquals(3, real.micOpened.get());
        assertEquals("fake devices", d.describe(ME));
    }

    @Test
    void aWavForOneSideLeavesTheOtherSilent() throws Exception {
        var d = devices("", dir.resolve("spk-{callid}.wav").toString());
        try (var mic = d.microphone("Q4", ME); var spk = d.speaker("Q4", ME)) {
            assertInstanceOf(SilentPort.class, mic);
            spk.frame(FakeDevices.frame((short) 5));
        }
        assertEquals(5, new WavFrames(dir.resolve("spk-Q4.wav")).samples[0]);
        assertEquals(0, real.micOpened.get());
    }

    @Test
    void aNumberSeenOnceStaysOwnWhileItsConnectorRestarts() {
        var ids = new AtomicReference<>(List.of("15550001111:36@s.whatsapp.net"));
        var own = QuietTest.own(ids::get, ConcurrentHashMap.newKeySet());
        assertFalse(own.test(STRANGER));
        ids.set(List.of());
        assertTrue(own.test(ME));
        assertFalse(own.test(STRANGER) || own.test(null) || own.test("120363000000000001@g.us"));
    }

    @Test
    void theHoursOfTheStartFlag() {
        assertEquals(0, QuietTest.hours(List.of("--background")));
        assertEquals(4, QuietTest.hours(List.of("--quiet-test")));
        assertEquals(12, QuietTest.hours(List.of("--quiet-test=99")));
        assertEquals(0, QuietTest.hours(List.of("--quiet-test=soon")));
    }
}
