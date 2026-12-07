package chatsgate.whatsappfx.daemon.call;

/**
 * Joins the other side's frames without a click: the last 5 ms of each frame is held back until the next one is known. A frame
 * that follows on is played straight after it; one that does not (frames were dropped) is cross-faded into it; a gap fades it out
 * to silence, and the frame after a gap fades in. Mono floats at 16 kHz.
 */
final class Declick {

    static final int FADE = PcmTap.SAMPLE_RATE / 200;

    @FunctionalInterface
    interface Sink {
        void write(float[] mono, int n) throws Exception;
    }

    final Sink sink;
    final float[] tail = new float[FADE];
    boolean held;

    Declick(Sink sink) {
        this.sink = sink;
    }

    void play(float[] f, boolean joined) throws Exception {
        var n = f.length;
        var out = new float[n];
        int len;
        if (held && joined) {
            System.arraycopy(tail, 0, out, 0, FADE);
            System.arraycopy(f, 0, out, FADE, n - FADE);
            len = n;
        } else {
            for (var i = 0; i < FADE; i++) {
                var w = (i + 0.5f) / FADE;
                out[i] = (held ? tail[i] * (1 - w) : 0) + f[i] * w;
            }
            System.arraycopy(f, FADE, out, FADE, n - 2 * FADE);
            len = n - FADE;
        }
        System.arraycopy(f, n - FADE, tail, 0, FADE);
        held = true;
        sink.write(out, len);
    }

    void gap(int samples) throws Exception {
        var out = new float[Math.max(samples, FADE)];
        if (held) for (var i = 0; i < FADE; i++) out[i] = tail[i] * (1 - (i + 0.5f) / FADE);
        held = false;
        sink.write(out, out.length);
    }
}
