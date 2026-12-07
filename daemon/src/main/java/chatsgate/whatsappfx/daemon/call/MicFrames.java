package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.AudioFormat;

import java.util.Arrays;

/** A microphone's own format (any rate, mono or stereo, 16-bit) cut into the call's frames: 960 samples of 16 kHz mono, 60 ms. */
final class MicFrames {

    final int channels, deviceFrameBytes;
    final Resampler resampler;
    float[] held = new float[PcmTap.FRAME_SAMPLES * 2];
    int count;

    MicFrames(AudioFormat device) {
        channels = device.getChannels();
        deviceFrameBytes = bytesPerFrame(device);
        resampler = new Resampler((int) device.getSampleRate(), PcmTap.SAMPLE_RATE);
    }

    /** The bytes of one 60 ms frame in {@code f}. */
    static int bytesPerFrame(AudioFormat f) {
        return Math.round(f.getSampleRate() * 0.06f) * f.getFrameSize();
    }

    void push(byte[] device, int bytes) {
        var mono = PcmConvert.mono(device, bytes, channels);
        var y = resampler.process(mono, mono.length);
        if (count + y.length > held.length) held = Arrays.copyOf(held, Math.max(held.length * 2, count + y.length));
        System.arraycopy(y, 0, held, count, y.length);
        count += y.length;
    }

    /** Fills {@code pcm} (one frame of 16 kHz mono 16-bit) when a whole frame is held. */
    boolean next(byte[] pcm) {
        var n = pcm.length / 2;
        if (count < n) return false;
        for (var i = 0; i < n; i++) {
            var s = PcmConvert.sample(held[i]);
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
        }
        System.arraycopy(held, n, held, 0, count - n);
        count -= n;
        return true;
    }
}
