package chatsgate.whatsappfx.ui.voice;

import chatsgate.whatsappfx.daemon.call.PcmPort;
import chatsgate.whatsappfx.daemon.call.PcmTap;

import module java.base;

/** A made-up microphone for the tests: a 300 Hz hum at {@code amplitude}, at the pace of a real one (60 ms a frame). No sound device is touched. */
public final class FakeMic implements PcmPort {

    final double amplitude;
    final long start = System.nanoTime();
    long sample, frames;
    public volatile boolean closed;

    public FakeMic(double amplitude) {
        this.amplitude = amplitude;
    }

    @Override
    public void frame(byte[] pcm) throws IOException {
        if (closed) throw new IOException("closed");
        var due = start + ++frames * 60_000_000L;
        for (long wait; (wait = due - System.nanoTime()) > 0 && !closed; ) LockSupport.parkNanos(wait);
        for (var i = 0; i < pcm.length / 2; i++, sample++) {
            var s = (short) (amplitude * 32767 * Math.sin(2 * Math.PI * 300 * sample / PcmTap.SAMPLE_RATE));
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
        }
    }

    @Override
    public void close() { closed = true; }
}
