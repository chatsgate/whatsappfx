package chatsgate.whatsappfx.cobalt;

import java.util.*;

/** Tells lost, late and doubled voice packets of the other side apart by their numbers (meowcaller/audio_stats.go). One thread writes. */
final class VoiceCount {
    private static final int WINDOW = 64;

    volatile long received, lost, late, doubled;
    private final Map<Integer, long[]> streams = new HashMap<>(); // per stream: the highest number, and which of the 64 up to it came

    void arrived(int source, int sequence) {
        var stream = streams.get(source);
        var step = stream == null ? 0 : (short) (sequence - stream[0]);
        if (stream == null || step > 1000 || step < -1000) { // the first one, or a stream that began anew
            streams.put(source, new long[]{sequence, 1});
            received++;
        } else if (step > 0) {
            received++;
            lost += step - 1; // one of the gap that still comes is late, not lost
            stream[1] = step >= WINDOW ? 1 : stream[1] << step | 1;
            stream[0] = sequence;
        } else if (-step < WINDOW && (stream[1] >>> -step & 1) == 1) {
            doubled++;
        } else {
            late++;
            if (-step < WINDOW) stream[1] |= 1L << -step;
            if (lost > 0) lost--;
        }
    }
}
