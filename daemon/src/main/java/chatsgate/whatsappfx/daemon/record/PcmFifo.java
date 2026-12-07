package chatsgate.whatsappfx.daemon.record;

import java.util.Arrays;

/** Samples waiting for the other voice before they can be written as stereo. One thread only. */
final class PcmFifo {

    short[] buf = new short[16_000];
    int len;

    void add(short[] pcm, int n) {
        if (len + n > buf.length) buf = Arrays.copyOf(buf, Math.max(buf.length * 2, len + n));
        System.arraycopy(pcm, 0, buf, len, n);
        len += n;
    }

    void silence(int n) {
        if (len + n > buf.length) buf = Arrays.copyOf(buf, Math.max(buf.length * 2, len + n));
        Arrays.fill(buf, len, len + n, (short) 0);
        len += n;
    }

    /** Takes the first {@code n}. */
    short[] take(int n) {
        var out = Arrays.copyOf(buf, n);
        System.arraycopy(buf, n, buf, 0, len - n);
        len -= n;
        return out;
    }
}
