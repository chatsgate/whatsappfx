package chatsgate.whatsappfx.ui.voice;

import module java.base;

/**
 * The bars WhatsApp draws on a voice note: 64 values from 0 to 100, the mean loudness of 64 equal stretches of the recording, the
 * loudest stretch at 100. Fed one value per 20 ms frame.
 */
final class Waveform {

    static final int BARS = 64;

    double[] frames = new double[512];
    int count;

    /** The mean of the absolute sample values of one frame. */
    void add(short[] pcm, int n) {
        var sum = 0L;
        for (var i = 0; i < n; i++) sum += Math.abs((int) pcm[i]);
        if (count == frames.length) frames = Arrays.copyOf(frames, count * 2);
        frames[count++] = n == 0 ? 0 : (double) sum / n;
    }

    byte[] bars() {
        var bars = new double[BARS];
        if (count == 0) return new byte[BARS];
        for (var b = 0; b < BARS; b++) {
            var from = (int) ((long) b * count / BARS);
            var to = Math.max(from + 1, (int) ((long) (b + 1) * count / BARS));
            var sum = 0.0;
            for (var i = from; i < Math.min(to, count); i++) sum += frames[i];
            bars[b] = sum / Math.max(1, Math.min(to, count) - from);
        }
        var top = Arrays.stream(bars).max().orElse(0);
        var out = new byte[BARS];
        for (var b = 0; b < BARS; b++) out[b] = (byte) (top <= 0 ? 0 : Math.round(bars[b] * 100 / top));
        return out;
    }
}
