package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The call's rate conversion: a sine keeps its frequency and level, frame boundaries leave no trace, and nothing folds back. */
class ResamplerTest {

    /** One second of a sine at {@code freq} (amplitude 0.5) through a resampler, fed {@code chunk} input samples at a time. */
    static float[] through(int in, int out, double freq, int chunk) {
        var r = new Resampler(in, out);
        var x = Tone.sine(freq, in, in, 0.5, 0);
        var parts = new ArrayList<float[]>();
        for (var at = 0; at < x.length; at += chunk) {
            var n = Math.min(chunk, x.length - at);
            parts.add(r.process(Arrays.copyOfRange(x, at, at + n), n));
        }
        return Tone.concat(parts);
    }

    static void assertSine(float[] y, int rate, double freq) {
        assertEquals(rate, y.length, 1, "one second in, one second out");
        int from = rate / 20, to = y.length - rate / 50;
        var fit = Tone.fit(y, from, to, freq, rate);
        assertEquals(0.5, fit[0], 0.5 * 0.0116, "level within 0.1 dB at " + freq + " Hz: " + fit[0]);
        var rest = Tone.db(fit[1] / fit[0]);
        assertTrue(rest < -60, "only the sine is left, across every frame boundary: the rest is " + rest + " dB");
        assertEquals(freq, Tone.frequency(y, from, to, rate), freq * 0.001, "frequency");
    }

    @Test
    void down48kTo16kInCallFrames() {
        assertSine(through(48000, 16000, 1000, 2880), 16000, 1000);
        assertSine(through(48000, 16000, 6000, 2880), 16000, 6000);
    }

    @Test
    void up16kTo48kInCallFrames() {
        assertSine(through(16000, 48000, 1000, 960), 48000, 1000);
        assertSine(through(16000, 48000, 440, 960), 48000, 440);
    }

    @Test
    void down44k1To16kInCallFrames() {
        assertSine(through(44100, 16000, 1000, 2646), 16000, 1000);
        assertSine(through(44100, 16000, 3000, 2646), 16000, 3000);
    }

    @Test
    void up16kTo44k1InCallFrames() {
        assertSine(through(16000, 44100, 1000, 960), 44100, 1000);
    }

    @Test
    void whatIsAbove8kHzDoesNotFoldBack() {
        for (var c : new int[][]{{48000, 12000}, {48000, 9000}, {44100, 9000}, {44100, 14000}}) {
            var y = through(c[0], 16000, c[1], 4410);
            var level = Tone.db(Tone.rms(y, 800, y.length) / (0.5 / Math.sqrt(2)));
            assertTrue(level < -70, c[1] + " Hz at " + c[0] + " Hz left " + level + " dB in 16 kHz");
        }
    }

    @Test
    void howTheStreamIsCutChangesNothing() {
        var whole = through(44100, 16000, 1234, 44100);
        for (var chunk : new int[]{1, 7, 333, 2646}) assertArrayEquals(whole, through(44100, 16000, 1234, chunk), "chunks of " + chunk);
        var up = through(16000, 48000, 777, 16000);
        assertArrayEquals(up, through(16000, 48000, 777, 13));
    }

    @Test
    void theSameRatePassesStraightThrough() {
        var x = Tone.sine(440, 16000, 960, 0.3, 0);
        assertArrayEquals(x, new Resampler(16000, 16000).process(x, x.length));
    }
}
