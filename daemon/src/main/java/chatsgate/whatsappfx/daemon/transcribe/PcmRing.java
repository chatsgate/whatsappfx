package chatsgate.whatsappfx.daemon.transcribe;

/**
 * The last few minutes of one voice, addressed by sample position since the stream began (16 kHz), so an utterance can be cut out
 * again by its times after the live engine has finished it. Older audio is overwritten. Thread-safe.
 */
public final class PcmRing {

    final short[] buf;
    long written;

    public PcmRing(int seconds) { buf = new short[seconds * 16_000]; }

    public synchronized void write(short[] pcm) {
        for (var s : pcm) buf[(int) (written++ % buf.length)] = s;
    }

    /** Appends {@code n} samples of silence. */
    public synchronized void silence(long n) {
        for (var i = 0L; i < n; i++) buf[(int) (written++ % buf.length)] = 0;
    }

    /** The position the next sample will have. */
    public synchronized long position() { return written; }

    /** The oldest position still held. */
    public synchronized long oldest() { return Math.max(0, written - buf.length); }

    /** Samples {@code from} (inclusive) to {@code to} (exclusive), clipped to what is still held; empty when nothing is. */
    public synchronized short[] cut(long from, long to) {
        var a = Math.max(from, oldest());
        var b = Math.min(to, written);
        if (b <= a) return new short[0];
        var out = new short[(int) (b - a)];
        for (var i = 0; i < out.length; i++) out[i] = buf[(int) ((a + i) % buf.length)];
        return out;
    }
}
