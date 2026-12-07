package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/** A 16-bit PCM WAV file cut into 60 ms frames of 16 kHz mono, for feeding the audio tap with no call: other rates and stereo are converted crudely. */
final class WavFrames {

    final short[] samples;

    WavFrames(Path wav) throws IOException {
        var b = ByteBuffer.wrap(Files.readAllBytes(wav)).order(ByteOrder.LITTLE_ENDIAN);
        int channels = 1, rate = 16000, bits = 16, dataAt = -1, dataLen = 0;
        var pos = 12;
        while (pos + 8 <= b.limit()) {
            var id = new String(b.array(), pos, 4, java.nio.charset.StandardCharsets.US_ASCII);
            var len = b.getInt(pos + 4);
            if (id.equals("fmt ")) { channels = b.getShort(pos + 10); rate = b.getInt(pos + 12); bits = b.getShort(pos + 22); }
            if (id.equals("data")) { dataAt = pos + 8; dataLen = Math.min(len < 0 ? Integer.MAX_VALUE : len, b.limit() - dataAt); break; }
            pos += 8 + len + (len & 1);
        }
        if (dataAt < 0 || bits != 16) throw new IOException("not a 16-bit PCM wav: " + wav);
        var n = dataLen / 2 / channels;
        var mono = new short[n];
        for (var i = 0; i < n; i++) mono[i] = b.getShort(dataAt + i * 2 * channels);
        if (rate == 16000) { samples = mono; return; }
        var out = new short[(int) ((long) n * 16000 / rate)];
        for (var i = 0; i < out.length; i++) {
            var src = (double) i * rate / 16000;
            var a = (int) src;
            var c = Math.min(a + 1, n - 1);
            out[i] = (short) (mono[a] + (mono[c] - mono[a]) * (src - a));
        }
        samples = out;
    }

    int frames() { return (samples.length + PcmTap.FRAME_SAMPLES - 1) / PcmTap.FRAME_SAMPLES; }

    short[] frame(int i) {
        var f = new short[PcmTap.FRAME_SAMPLES];
        var from = i * PcmTap.FRAME_SAMPLES;
        if (from < samples.length) System.arraycopy(samples, from, f, 0, Math.min(f.length, samples.length - from));
        return f;
    }
}
