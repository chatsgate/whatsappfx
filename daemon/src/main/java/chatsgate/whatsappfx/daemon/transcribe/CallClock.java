package chatsgate.whatsappfx.daemon.transcribe;

/**
 * The clock of a call's transcript: zero at the first sound of the call (either voice), shared by both voices and by every span of
 * transcription in the call (turned off and on again), so all its lines can be ordered and compared.
 */
public final class CallClock {

    static final int RATE = 16_000;

    long zero = Long.MIN_VALUE;

    /** The zero, set by the first frame ({@code nanoTime} is when it arrived, so its sound began a frame earlier). */
    synchronized long zero(long nanoTime, int frameSamples) {
        if (zero == Long.MIN_VALUE) zero = nanoTime - frameSamples * 1_000_000_000L / RATE;
        return zero;
    }

    /** Where a frame that arrived at {@code nanoTime} begins, in samples on this clock. */
    long position(long nanoTime, int frameSamples) {
        return (long) ((nanoTime - zero(nanoTime, frameSamples)) * (RATE / 1e9)) - frameSamples;
    }

    synchronized boolean started() { return zero != Long.MIN_VALUE; }
}
