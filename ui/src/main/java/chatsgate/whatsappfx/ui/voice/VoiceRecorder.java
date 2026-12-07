package chatsgate.whatsappfx.ui.voice;

import chatsgate.whatsappfx.daemon.call.PcmPort;
import chatsgate.whatsappfx.daemon.call.PcmTap;

import module java.base;

/**
 * One voice message being recorded (PRP 0017). {@link #start} opens the microphone on a thread of its own and encodes every 60 ms as it
 * comes, so stopping is quick. The microphone is opened only by start (the person pressed record) and closed when recording ends;
 * {@link #cancel}, and a recording that failed, delete the file. It ends by itself at its length limit ({@link #full}).
 */
public final class VoiceRecorder {

    static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    static final long SWEEP_AFTER_MS = 3_600_000;

    final Callable<PcmPort> mic;
    final Path file;
    final long maxSamples;
    final CountDownLatch done = new CountDownLatch(1);
    volatile boolean stopping, full;
    volatile double level;
    volatile long millis;
    volatile Throwable failed;
    volatile PcmPort port;
    VoiceEncoder encoder;

    VoiceRecorder(Callable<PcmPort> mic, Path file, long maxMillis) {
        this.mic = mic;
        this.file = file;
        maxSamples = maxMillis * VoiceEncoder.RATE / 1000;
    }

    /** Starts recording into a new file in {@code dir}; leftovers there older than an hour (a crash) are removed first. */
    public static VoiceRecorder start(Callable<PcmPort> mic, Path dir, long maxMillis) throws IOException {
        Files.createDirectories(dir);
        sweep(dir);
        var r = new VoiceRecorder(mic, dir.resolve("voice-" + LocalDateTime.now().format(NAME) + ".ogg"), maxMillis);
        Thread.ofPlatform().daemon().name("voice message").start(r::run);
        return r;
    }

    void run() {
        try (var out = new BufferedOutputStream(Files.newOutputStream(file)); var p = mic.call()) {
            port = p;
            var enc = new VoiceEncoder(out);
            var frame = new byte[PcmTap.FRAME_SAMPLES * 2];
            var pcm = new short[PcmTap.FRAME_SAMPLES];
            var total = 0L;
            while (!stopping && total < maxSamples) {
                p.frame(frame);
                for (var i = 0; i < pcm.length; i++) pcm[i] = (short) ((frame[2 * i] & 0xff) | (frame[2 * i + 1] << 8));
                var n = (int) Math.min(pcm.length, maxSamples - total);
                enc.write(pcm, n);
                total += n;
                level = rms(pcm);
                millis = enc.millis();
            }
            enc.finish();
            encoder = enc;
            full = total >= maxSamples;
        } catch (Throwable t) {
            failed = t;
        } finally {
            port = null;
            done.countDown();
        }
    }

    /** How loud the last 60 ms were, 0 to 1. */
    public double level() { return level; }

    public long millis() { return millis; }

    /** It stopped by itself at the limit: the file is finished and the microphone closed. */
    public boolean full() { return full && done.getCount() == 0; }

    /** Why it stopped by itself (the microphone did not open, or failed), or null while all is well. */
    public String failure() { return failed == null || done.getCount() > 0 ? null : message(failed); }

    /** Stops and finishes the file. On a failure the file is deleted and the reason thrown. */
    public VoiceNote stop() throws IOException {
        end();
        if (failed != null || encoder == null) {
            delete();
            throw new IOException(failed == null ? "the recording did not finish" : message(failed), failed);
        }
        return new VoiceNote(file, encoder.millis(), (int) Math.max(1, (encoder.millis() + 500) / 1000), encoder.wave.bars());
    }

    /** Stops and deletes the file. */
    public void cancel() {
        end();
        delete();
    }

    public Path file() { return file; }

    void end() {
        stopping = true;
        try {
            if (done.await(2, TimeUnit.SECONDS)) return;
            var p = port; // a microphone that stopped delivering: closing the line ends the blocked read
            if (p != null) p.close();
            done.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    void delete() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            file.toFile().deleteOnExit();
        }
    }

    static double rms(short[] pcm) {
        var sum = 0.0;
        for (var s : pcm) sum += (double) s * s;
        return Math.clamp(Math.sqrt(sum / Math.max(1, pcm.length)) / 8000.0, 0, 1);
    }

    static String message(Throwable t) {
        return t.getMessage() == null ? t.toString() : t.getMessage();
    }

    static void sweep(Path dir) throws IOException {
        try (var old = Files.list(dir)) {
            for (var f : old.toList())
                if (f.getFileName().toString().startsWith("voice-") && Files.getLastModifiedTime(f).toMillis() < System.currentTimeMillis() - SWEEP_AFTER_MS)
                    Files.deleteIfExists(f);
        }
    }
}
