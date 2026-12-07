package chatsgate.whatsappfx.daemon.call;

import java.util.Arrays;

/**
 * Sample-rate conversion for one stream of mono samples, fed in pieces of any size: a polyphase windowed-sinc filter (Kaiser,
 * about 80 dB) for the ratio out/in reduced to L/M. The low-pass sits at the lower of the two Nyquist frequencies (pass to 40%,
 * stop from 50% of the lower rate), so going down nothing folds back and going up no image is left. The last input samples are
 * kept between calls and the phase carries on, so cutting the stream into frames changes nothing in the output.
 */
final class Resampler {

    static final double STOP_DB = 80, PASS = 0.40, STOP = 0.50;

    final int in, out, up, down, taps;
    final float[] table;
    float[] history;
    int next, phase;

    Resampler(int in, int out) {
        this.in = in;
        this.out = out;
        var g = gcd(in, out);
        up = out / g;
        down = in / g;
        var low = Math.min(in, out);
        var width = 2 * Math.PI * (STOP - PASS) * low / in;
        taps = in == out ? 1 : (int) Math.ceil((STOP_DB - 8) / (2.285 * width)) | 1;
        table = in == out ? new float[]{1} : table(up, taps, (PASS + STOP) / 2 * low / ((double) in * up));
        history = new float[taps - 1];
        next = taps - 1;
    }

    /** The resampled continuation of everything fed so far. */
    float[] process(float[] x, int n) {
        if (in == out) return Arrays.copyOf(x, n);
        var keep = taps - 1;
        var buf = new float[keep + n];
        System.arraycopy(history, 0, buf, 0, keep);
        System.arraycopy(x, 0, buf, keep, n);
        var y = new float[(int) ((long) (buf.length - next) * up / down) + 2];
        var count = 0;
        while (next < buf.length) {
            var s = 0f;
            for (int k = 0, j = phase * taps; k < taps; k++, j++) s += table[j] * buf[next - k];
            if (count == y.length) y = Arrays.copyOf(y, count * 2);
            y[count++] = s;
            phase += down;
            next += phase / up;
            phase %= up;
        }
        System.arraycopy(buf, buf.length - keep, history, 0, keep);
        next -= buf.length - keep;
        return count == y.length ? y : Arrays.copyOf(y, count);
    }

    /** The prototype low-pass at the rate in*up ({@code cutoff} in cycles per sample there, gain {@code up}), phase by phase: tap k of phase p at p*taps+k. */
    static float[] table(int up, int taps, double cutoff) {
        var len = up * taps;
        var h = new double[len];
        var mid = (len - 1) / 2.0;
        var beta = 0.1102 * (STOP_DB - 8.7);
        var norm = bessel0(beta);
        var sum = 0.0;
        for (var j = 0; j < len; j++) {
            var t = j - mid;
            var w = bessel0(beta * Math.sqrt(Math.max(0, 1 - Math.pow(t / (mid + 1), 2)))) / norm;
            var x = 2 * cutoff * t;
            h[j] = 2 * cutoff * (x == 0 ? 1 : Math.sin(Math.PI * x) / (Math.PI * x)) * w;
            sum += h[j];
        }
        var f = new float[len];
        for (var p = 0; p < up; p++) for (var k = 0; k < taps; k++) f[p * taps + k] = (float) (h[p + k * up] * up / sum);
        return f;
    }

    static double bessel0(double x) {
        double sum = 1, term = 1, q = x * x / 4;
        for (var k = 1; k < 64 && term > 1e-12 * sum; k++) {
            term *= q / ((double) k * k);
            sum += term;
        }
        return sum;
    }

    static int gcd(int a, int b) { return b == 0 ? a : gcd(b, a % b); }
}
