package chatsgate.whatsappfx.daemon.call;

/** 16-bit little-endian PCM to and from mono floats (-1..1): the channels of a frame averaged going in, the one copied to each going out. */
final class PcmConvert {

    private PcmConvert() {}

    static float[] mono(byte[] pcm, int bytes, int channels) {
        var frames = bytes / (2 * channels);
        var out = new float[frames];
        for (int i = 0, b = 0; i < frames; i++) {
            var sum = 0;
            for (var c = 0; c < channels; c++, b += 2) sum += (short) ((pcm[b] & 0xff) | (pcm[b + 1] << 8));
            out[i] = sum / (32768f * channels);
        }
        return out;
    }

    static byte[] pcm(float[] mono, int n, int channels) {
        var out = new byte[n * 2 * channels];
        for (int i = 0, b = 0; i < n; i++) {
            var s = sample(mono[i]);
            for (var c = 0; c < channels; c++, b += 2) {
                out[b] = (byte) s;
                out[b + 1] = (byte) (s >> 8);
            }
        }
        return out;
    }

    static short sample(float v) {
        var s = Math.round(v * 32768f);
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, s));
    }
}
