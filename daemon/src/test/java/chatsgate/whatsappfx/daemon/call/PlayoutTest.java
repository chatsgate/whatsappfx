package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The speaker's jitter buffer against a stand-in device (48 kHz): frames that follow on play as one tone, a late frame is a soft gap,
 * too much waiting is dropped with a cross-fade, and nowhere does the output jump by more than the tone itself moves (a click would).
 */
class PlayoutTest {

    static final double SLOPE = 2 * Math.PI * 440 * 0.5 / 48000;

    final List<float[]> out = Collections.synchronizedList(new ArrayList<>());
    final AtomicInteger buffered = new AtomicInteger();

    Playout playout() {
        return new Playout(SoundOpen.pcm(48000, 2), (b, n) -> out.add(PcmConvert.mono(b, n, 2)), buffered::get);
    }

    static int ms(int ms) { return 48 * 4 * ms; }

    /** Frame k of one unbroken 440 Hz tone, as the socket brings it. */
    static byte[] frame(int k) { return PcmConvert.pcm(Tone.sine(440, 16000, 960, 0.5, k * 960L), 960, 1); }

    void assertNoClick(float[] y) {
        var step = Tone.maxStep(y, 0, y.length);
        assertTrue(step < SLOPE * 1.3, "biggest step " + step + ", the tone's own " + SLOPE);
    }

    @Test
    void framesThatFollowOnPlayAsOneUnbrokenTone() throws Exception {
        var p = playout();
        buffered.set(ms(100));
        for (var k = 0; k < 10; k++) {
            p.offer(frame(k));
            p.step(0);
        }
        var y = Tone.concat(out);
        assertEquals(3 * (10 * 960 - Declick.FADE), y.length, 3, "all of it, less the 5 ms held back for the next frame");
        var fit = Tone.fit(y, 1000, y.length, 440, 48000);
        assertEquals(0.5, fit[0], 0.006);
        assertTrue(Tone.db(fit[1] / fit[0]) < -60, "rest " + Tone.db(fit[1] / fit[0]) + " dB");
        assertEquals(440, Tone.frequency(y, 1000, y.length, 48000), 0.5);
        assertEquals("10 frames, 0 gaps filled, 0 dropped, 0 quiet ones skipped", p.counts());
        assertEquals("held 100 to 100 ms when a frame came, 10 frames, 0 gaps filled, 0 dropped, 0 quiet ones skipped", p.levels());
        assertNoClick(y);
    }

    @Test
    void aLateFrameIsASoftGapNotAClick() throws Exception {
        var p = playout();
        buffered.set(ms(100));
        for (var k = 0; k < 5; k++) { p.offer(frame(k)); p.step(0); }
        p.step(0);
        assertEquals(0, p.gaps, "the device still holds enough: nothing is added");
        buffered.set(ms(10));
        p.step(0);
        p.step(0);
        assertEquals(2, p.gaps);
        buffered.set(ms(100));
        for (var k = 8; k < 12; k++) { p.offer(frame(k)); p.step(0); }
        var y = Tone.concat(out);
        assertNoClick(y);
        var quiet = 0;
        var longest = 0;
        for (var v : y) { quiet = Math.abs(v) < 1e-3 ? quiet + 1 : 0; longest = Math.max(longest, quiet); }
        assertTrue(longest >= 48 * 30, "the gap is silence: " + longest + " samples");
    }

    @Test
    void tooMuchWaitingDropsTheOldestWithACrossFade() throws Exception {
        var p = playout();
        buffered.set(ms(100));
        p.offer(frame(0));
        p.step(0);
        buffered.set(ms(320));
        for (var k = 1; k < 4; k++) p.offer(frame(k));
        p.step(0);
        assertEquals(2, p.dropped, "320 ms in the device: only one more frame fits under 420 ms");
        assertEquals(2, p.frames);
        assertNoClick(Tone.concat(out));
    }

    @Test
    void inRealTimeAHoleInTheArrivalsIsFilledAndTheDeviceNeverRunsDry() throws Exception {
        var device = new FakeDevice(96000);
        var p = new Playout(SoundOpen.pcm(48000, 1), (b, n) -> { out.add(PcmConvert.mono(b, n, 1)); device.wrote(n); }, device::buffered);
        var t = Thread.ofPlatform().start(() -> { try { p.run(); } catch (Exception e) { throw new IllegalStateException(e); } });
        Thread.sleep(100);
        var start = System.nanoTime();
        for (var k = 0; k < 16; k++) {
            if (k < 5 || k >= 10) p.offer(frame(k));
            Thread.sleep(Math.max(0, (start + (k + 1) * 60_000_000L - System.nanoTime()) / 1_000_000));
        }
        Thread.sleep(150);
        p.close();
        t.join(1000);
        assertEquals(11, p.frames);
        assertTrue(p.gaps >= 10, "the 300 ms without frames is filled: " + p.counts());
        assertTrue(device.dryMs() < 20, "the device ran dry for " + device.dryMs() + " ms");
        var y = Tone.concat(out);
        var step = Tone.maxStep(y, 0, y.length);
        assertTrue(step < SLOPE * 1.3, "biggest step " + step);
    }
}
