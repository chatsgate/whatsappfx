package chatsgate.whatsappfx.daemon.call;

/** A stand-in playback device that plays in real time from the first write: what it still holds, and for how long it ran out. */
final class FakeDevice {

    final double bytesPerNano;
    long written, last = System.nanoTime();
    double played, dryNanos;
    boolean began;

    FakeDevice(int bytesPerSecond) {
        bytesPerNano = bytesPerSecond / 1e9;
    }

    synchronized void advance() {
        var now = System.nanoTime();
        var dt = now - last;
        last = now;
        if (!began) return;
        var could = played + dt * bytesPerNano;
        if (could > written) {
            dryNanos += (could - written) / bytesPerNano;
            played = written;
        } else played = could;
    }

    synchronized void wrote(int n) {
        advance();
        began = true;
        written += n;
    }

    synchronized int buffered() {
        advance();
        return (int) (written - played);
    }

    synchronized double dryMs() { return dryNanos / 1e6; }
}
