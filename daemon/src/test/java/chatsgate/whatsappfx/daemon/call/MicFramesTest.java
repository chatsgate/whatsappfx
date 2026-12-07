package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** A microphone in another format than the call's: its stereo or 48/44.1 kHz becomes whole 16 kHz mono frames, at the right pitch and level. */
class MicFramesTest {

    /** {@code count} frames (60 ms each) of a 440 Hz sine in the device's format, left at {@code left}, right at {@code right}, through MicFrames 60 ms at a time. */
    static float[] frames(int rate, int channels, double left, double right, int count) {
        var device = SoundOpen.pcm(rate, channels);
        var m = new MicFrames(device);
        var n = rate * 6 / 100 * count;
        var l = Tone.sine(440, rate, n, left, 0);
        var r = Tone.sine(440, rate, n, right, 0);
        var bytes = new byte[n * 2 * channels];
        for (int i = 0, b = 0; i < n; i++)
            for (var c = 0; c < channels; c++, b += 2) {
                var s = PcmConvert.sample(c == 0 ? l[i] : r[i]);
                bytes[b] = (byte) s;
                bytes[b + 1] = (byte) (s >> 8);
            }
        var out = new ArrayList<float[]>();
        var frame = new byte[CallAudio.FRAME_BYTES];
        for (var at = 0; at < bytes.length; at += m.deviceFrameBytes) {
            m.push(Arrays.copyOfRange(bytes, at, at + m.deviceFrameBytes), m.deviceFrameBytes);
            while (m.next(frame)) out.add(PcmConvert.mono(frame, frame.length, 1));
        }
        assertTrue(out.stream().allMatch(x -> x.length == PcmTap.FRAME_SAMPLES));
        return Tone.concat(out);
    }

    @Test
    void stereo48kBecomesMono16kFrames() {
        var y = frames(48000, 2, 0.4, 0.4, 34);
        assertEquals(34 * 960, y.length, "60 ms of microphone, one 60 ms frame");
        var fit = Tone.fit(y, 800, y.length, 440, 16000);
        assertEquals(0.4, fit[0], 0.4 * 0.0116);
        assertTrue(Tone.db(fit[1] / fit[0]) < -60, "rest " + Tone.db(fit[1] / fit[0]));
        assertEquals(440, Tone.frequency(y, 800, y.length, 16000), 0.5);
    }

    @Test
    void oneChannelOfTwoIsHalfTheLevel() {
        var y = frames(44100, 2, 0.6, 0, 17);
        assertEquals(17 * 960, y.length);
        assertEquals(0.3, Tone.fit(y, 800, y.length, 440, 16000)[0], 0.3 * 0.0116);
    }

    @Test
    void mono44k1And16kGiveWholeFrames() {
        var y = frames(44100, 1, 0.5, 0.5, 17);
        assertEquals(17 * 960, y.length);
        assertEquals(440, Tone.frequency(y, 800, y.length, 16000), 0.5);
        var same = frames(16000, 1, 0.5, 0.5, 17);
        assertEquals(17 * 960, same.length);
        assertEquals(0.5, Tone.fit(same, 0, same.length, 440, 16000)[0], 0.001);
    }
}
