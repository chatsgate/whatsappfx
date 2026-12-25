package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.locks.LockSupport;

/** A microphone that plays a WAV (16-bit; other rates and stereo converted) over and over, a pause between rounds, at the pace of a real one: 60 ms a frame. */
final class WavMicPort implements PcmPort {

    static final int PAUSE_SAMPLES = PcmTap.SAMPLE_RATE * 3 / 2;
    static final long FRAME_NANOS = 60_000_000L;

    final short[] samples;
    final long start = System.nanoTime();
    long frames;
    int pos;
    volatile boolean closed;

    WavMicPort(short[] samples) {
        this.samples = samples;
    }

    static WavMicPort open(Path wav) throws IOException {
        return new WavMicPort(new WavFrames(wav).samples);
    }

    @Override
    public void frame(byte[] pcm) throws IOException {
        var due = start + frames++ * FRAME_NANOS;
        for (long wait; (wait = due - System.nanoTime()) > 0 && !closed; ) LockSupport.parkNanos(wait);
        if (closed) throw new IOException("closed");
        var loop = samples.length + PAUSE_SAMPLES;
        for (var i = 0; i < pcm.length / 2; i++) {
            var s = pos < samples.length ? samples[pos] : 0;
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
            pos = (pos + 1) % loop;
        }
    }

    @Override public boolean test() { return true; }

    @Override
    public void close() {
        closed = true;
    }
}
