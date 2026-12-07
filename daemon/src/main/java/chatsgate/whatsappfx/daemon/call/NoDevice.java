package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.locks.LockSupport;

/**
 * Stands in for a microphone or speaker that would not open, so the call goes on (the other side is still heard by the transcript,
 * or can still hear this side): as a microphone it gives silence every 60 ms, as a speaker it drops what it is given.
 */
final class NoDevice implements PcmPort {

    final boolean microphone;
    final String notice;
    final long start = System.nanoTime();
    long frames;
    volatile boolean closed;

    NoDevice(boolean microphone, String why) {
        this.microphone = microphone;
        notice = (microphone ? "No microphone" : "No speaker") + ": " + why;
    }

    @Override
    public void frame(byte[] pcm) throws IOException {
        if (!microphone) return;
        var due = start + frames++ * WavMicPort.FRAME_NANOS;
        for (long wait; (wait = due - System.nanoTime()) > 0 && !closed; ) LockSupport.parkNanos(wait);
        if (closed) throw new IOException("closed");
        Arrays.fill(pcm, (byte) 0);
    }

    @Override
    public String notice() { return notice; }

    @Override
    public void close() { closed = true; }
}
