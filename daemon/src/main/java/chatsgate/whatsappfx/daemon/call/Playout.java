package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.AudioFormat;

import module java.base;

/**
 * The other side's frames on their way to the speaker: a small jitter buffer between the socket and the device. Frames are queued as
 * they arrive and written at the device's own pace, converted to its format. When none has come and the device holds less than
 * 40 ms, 20 ms of silence goes in (faded, so a late frame is a soft gap, not a click), which also leaves a little more cushion for
 * the next late one. The connector hands over two or more frames at once after a hold-up, so up to 420 ms may wait (device and queue
 * together): as many frames as the device takes ({@link SpeakerPort#BUFFER_FRAMES}, 360 ms) on top of the least it is kept at. Beyond
 * that the oldest frames are dropped and cross-faded over. At 180 ms, as it was, speech that had arrived was thrown away. While more
 * than 180 ms waits, frames with nothing to hear in them are skipped, so the delay a hold-up leaves goes away in the next pause and
 * not with a word.
 */
final class Playout {

    static final int FRAME_MS = 60, LOW_MS = 40, GAP_MS = 20, LONG_MS = 180, HIGH_MS = LOW_MS + GAP_MS + SpeakerPort.BUFFER_FRAMES * FRAME_MS;
    /** The loudest sample of a frame with nothing to hear in it: 46 dB under full. */
    static final float QUIET = 0.005f;

    @FunctionalInterface
    interface ByteSink {
        void write(byte[] pcm, int n) throws Exception;
    }

    final BlockingQueue<float[]> queue = new LinkedBlockingQueue<>();
    final Resampler resampler;
    final Declick declick;
    final int channels;
    final float bytesPerMs;
    final IntSupplier buffered;
    int highMs = HIGH_MS, longMs = LONG_MS;
    volatile boolean closed;
    boolean broken, started;
    long frames, gaps, dropped, skipped;
    float lowestMs = Float.MAX_VALUE, highestMs;

    /** {@code sink} blocks while the device is full; {@code bufferedBytes} is what the device holds and has not played yet. */
    Playout(AudioFormat device, ByteSink sink, IntSupplier bufferedBytes) {
        channels = device.getChannels();
        bytesPerMs = device.getSampleRate() * device.getFrameSize() / 1000f;
        resampler = new Resampler(PcmTap.SAMPLE_RATE, (int) device.getSampleRate());
        buffered = bufferedBytes;
        declick = new Declick((mono, n) -> {
            var y = resampler.process(mono, n);
            sink.write(PcmConvert.pcm(y, y.length, channels), y.length * 2 * channels);
        });
    }

    /** A frame from the socket (16 kHz mono 16-bit), copied: the caller reuses its array. */
    void offer(byte[] pcm) {
        if (!closed) queue.add(PcmConvert.mono(pcm, pcm.length, 1));
    }

    float bufferedMs() { return buffered.getAsInt() / bytesPerMs; }

    /** One step: play the next frame, or fill a gap when the device is about to run dry, or wait up to {@code waitMs} for a frame. */
    void step(long waitMs) throws Exception {
        var f = queue.poll(waitMs, TimeUnit.MILLISECONDS);
        if (f != null) {
            var held = bufferedMs();
            lowestMs = Math.min(lowestMs, held);
            highestMs = Math.max(highestMs, held);
            var joined = !broken;
            while (!queue.isEmpty() && bufferedMs() + FRAME_MS * (queue.size() + 1) > highMs) {
                f = queue.poll();
                joined = false;
                dropped++;
            }
            if (started && bufferedMs() + FRAME_MS * (queue.size() + 1) > longMs && quiet(f)) {
                skipped++;
                broken = true;
                return;
            }
            declick.play(f, joined);
            broken = false;
            started = true;
            frames++;
        } else if (bufferedMs() < LOW_MS) {
            declick.gap(PcmTap.SAMPLE_RATE * GAP_MS / 1000);
            broken = true;
            if (started) gaps++;
        }
    }

    static boolean quiet(float[] f) {
        for (var v : f) if (Math.abs(v) > QUIET) return false;
        return true;
    }

    void run() throws Exception {
        while (!closed) step(5);
    }

    void close() {
        closed = true;
        queue.clear();
    }

    /** What the device held each time a frame arrived: below {@link #LOW_MS} a gap is filled, above {@link #HIGH_MS} frames are dropped (the queue counts too). */
    String levels() {
        return frames == 0 ? "nothing played yet" : String.format(Locale.ROOT, "held %.0f to %.0f ms when a frame came, %s", lowestMs, highestMs, counts());
    }

    String counts() {
        return frames + " frames, " + gaps + " gaps filled, " + dropped + " dropped, " + skipped + " quiet ones skipped";
    }
}
