package chatsgate.whatsappfx.daemon.call;

import module java.base;

/**
 * A {@link Playout} and a speaker of {@link SpeakerPort#BUFFER_FRAMES} frames, both in invented time: frames come when the test says,
 * the device plays 1 ms per ms, and writing to a full one takes until there is room. Old or new limit, same arrivals, same result
 * every time.
 */
final class InventedSpeaker {

    static final int BYTES_PER_MS = 32, ROOM_MS = SpeakerPort.BUFFER_FRAMES * Playout.FRAME_MS;

    double now, heldMs, dryMs, waitedMs;
    boolean began;
    final Playout playout = new Playout(SoundOpen.pcm(16000, 1), (b, n) -> wrote(n), () -> (int) (heldMs * BYTES_PER_MS));

    /** {@code limits} are the two of {@link Playout}: how much may wait at all, and from where quiet frames are skipped. */
    InventedSpeaker(int highMs, int longMs) {
        playout.highMs = highMs;
        playout.longMs = longMs;
    }

    void pass(double ms) {
        now += ms;
        if (began && heldMs < ms) dryMs += ms - heldMs;
        heldMs = Math.max(0, heldMs - ms);
    }

    void wrote(int bytes) {
        began = true;
        var ms = (double) bytes / BYTES_PER_MS;
        if (heldMs + ms > ROOM_MS) pass(heldMs + ms - ROOM_MS);
        heldMs += ms;
    }

    /** Plays frames that come at these times; a frame whose number is in {@code quiet} has nothing in it. */
    InventedSpeaker play(List<Double> at, IntPredicate quiet) throws Exception {
        var waits = 0.0;
        for (var i = 0; i < at.size() || !playout.queue.isEmpty(); ) {
            for (; i < at.size() && at.get(i) <= now; i++) playout.offer(quiet.test(i) ? new byte[1920] : PlayoutTest.frame(i));
            var before = playout.frames;
            waits += playout.queue.isEmpty() ? 0 : heldMs + Playout.FRAME_MS * (playout.queue.size() - 1);
            var writtenAt = now;
            playout.step(0);
            if (playout.frames == before && now == writtenAt) pass(5);
        }
        waitedMs = waits / Math.max(1, playout.frames);
        return this;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s; %.1f s of speech thrown away, %.0f ms wait on average, device dry %.0f ms",
                playout.counts(), playout.dropped * Playout.FRAME_MS / 1000.0, waitedMs, dryMs);
    }
}
