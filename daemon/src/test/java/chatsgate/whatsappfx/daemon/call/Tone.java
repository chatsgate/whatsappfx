package chatsgate.whatsappfx.daemon.call;

/** Test signals and what is measured on them: a sine, the best-fitting sine's amplitude and what is left over, frequency, level, steps. */
final class Tone {

    private Tone() {}

    static float[] sine(double freq, double rate, int n, double amp, long from) {
        var y = new float[n];
        for (var i = 0; i < n; i++) y[i] = (float) (amp * Math.sin(2 * Math.PI * freq * (from + i) / rate));
        return y;
    }

    /** The amplitude of the sine at {@code freq} that best fits y[from..to), and the RMS of the rest (a glitch or a wrong frequency shows there). */
    static double[] fit(float[] y, int from, int to, double freq, double rate) {
        double ss = 0, sc = 0, cc = 0, ys = 0, yc = 0;
        for (var i = from; i < to; i++) {
            var w = 2 * Math.PI * freq * i / rate;
            double s = Math.sin(w), c = Math.cos(w);
            ss += s * s; sc += s * c; cc += c * c; ys += y[i] * s; yc += y[i] * c;
        }
        var det = ss * cc - sc * sc;
        var a = (ys * cc - yc * sc) / det;
        var b = (yc * ss - ys * sc) / det;
        var rest = 0.0;
        for (var i = from; i < to; i++) {
            var w = 2 * Math.PI * freq * i / rate;
            var e = y[i] - (a * Math.sin(w) + b * Math.cos(w));
            rest += e * e;
        }
        return new double[]{Math.hypot(a, b), Math.sqrt(rest / (to - from))};
    }

    /** Frequency from the rising zero crossings between the first and the last one in y[from..to). */
    static double frequency(float[] y, int from, int to, double rate) {
        int first = -1, last = -1, count = 0;
        for (var i = Math.max(from, 1); i < to; i++) {
            if (y[i - 1] < 0 && y[i] >= 0) {
                if (first < 0) first = i; else count++;
                last = i;
            }
        }
        return count == 0 ? 0 : count * rate / (last - first);
    }

    static double rms(float[] y, int from, int to) {
        var s = 0.0;
        for (var i = from; i < to; i++) s += y[i] * y[i];
        return Math.sqrt(s / (to - from));
    }

    static double db(double ratio) { return 20 * Math.log10(Math.max(ratio, 1e-12)); }

    /** The biggest change from one sample to the next. */
    static double maxStep(float[] y, int from, int to) {
        var m = 0.0;
        for (var i = Math.max(from, 1); i < to; i++) m = Math.max(m, Math.abs(y[i] - y[i - 1]));
        return m;
    }

    static float[] concat(java.util.List<float[]> parts) {
        var n = parts.stream().mapToInt(p -> p.length).sum();
        var out = new float[n];
        var at = 0;
        for (var p : parts) { System.arraycopy(p, 0, out, at, p.length); at += p.length; }
        return out;
    }
}
