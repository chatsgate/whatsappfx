package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.calls.stream.*;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * The sound of one call between the calling engine and the app, which owns microphone and speaker (callengine_audio.go): the app connects
 * to a port on this PC, sends the token and a newline, and then both ways carry bare frames of 60 ms, 960 samples of 16 bit at 16 kHz.
 */
final class CallSound implements AudioOutput, AudioInput {
    static final int SAMPLES = 960, BYTES = SAMPLES * 2;
    static final long FRAME_NS = 60_000_000;
    private static final int MIC_FRAMES = 4, SPEAKER_FRAMES = 8, CONNECT_MS = 180_000, TOKEN_MS = 5000;
    private static final byte[] END = {};
    private static final long STALL_MS = Long.getLong("wfx.stall", 0);

    final String token = token();
    final VoiceCount voice = new VoiceCount();
    volatile boolean muted;
    volatile long heardAt, silences, micDropped, speakerDropped;

    private final ServerSocket door;
    private final Runnable onVoice;
    private final BlockingQueue<short[]> mic = new ArrayBlockingQueue<>(MIC_FRAMES);
    private final BlockingQueue<byte[]> speaker = new ArrayBlockingQueue<>(SPEAKER_FRAMES);
    private final ByteBuffer cut = ByteBuffer.allocate(BYTES).order(ByteOrder.LITTLE_ENDIAN);
    private volatile Socket app;
    private volatile boolean closed, heard, sending;
    private volatile long asked;
    private long last = System.nanoTime(), samples;

    /** {@code onVoice} runs once, when the other side is heard for the first time. */
    CallSound(Runnable onVoice) throws IOException {
        this.onVoice = onVoice;
        door = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        thread("call-microphone").start(this::let);
    }

    /** Sound does not wait behind the rest of the program. */
    private static Thread.Builder thread(String name) { return Thread.ofPlatform().daemon().priority(Thread.MAX_PRIORITY).name(name); }

    int port() { return door.getLocalPort(); }

    private static String token() {
        var raw = new byte[32];
        new SecureRandom().nextBytes(raw);
        return HexFormat.of().formatHex(raw);
    }

    private void let() {
        try (door) {
            door.setSoTimeout(CONNECT_MS);
            while (!closed) {
                var each = door.accept();
                if (!known(each)) {
                    each.close();
                    continue;
                }
                app = each;
                if (closed) each.close();
                each.setTcpNoDelay(true);
                thread("call-speaker").start(() -> play(each));
                listen(each);
                return;
            }
        } catch (IOException over) {
            if (!closed) Out.log("calls: the sound of a call: " + over.getMessage());
        }
    }

    private boolean known(Socket each) {
        try {
            each.setSoTimeout(TOKEN_MS);
            var said = each.getInputStream().readNBytes(token.length() + 1);
            each.setSoTimeout(0);
            return MessageDigest.isEqual(said, (token + "\n").getBytes(StandardCharsets.US_ASCII));
        } catch (IOException silent) {
            return false;
        }
    }

    private void listen(Socket each) throws IOException {
        var in = new DataInputStream(new BufferedInputStream(each.getInputStream(), BYTES * 2));
        var bytes = new byte[BYTES];
        try {
            while (!closed) {
                in.readFully(bytes);
                var frame = new short[SAMPLES];
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(frame);
                while (!mic.offer(frame)) if (mic.poll() != null && sending) micDropped++; // the newest wins: a drop, not a growing delay
            }
        } catch (EOFException | SocketException gone) {
            // the app closed its end; the call goes on in silence until it is hung up
        }
    }

    private void play(Socket each) {
        try {
            var out = each.getOutputStream();
            for (byte[] frame; (frame = speaker.take()) != END; ) out.write(frame);
        } catch (IOException | InterruptedException gone) {
            // as above
        }
    }

    /** For finding faults: where the sending thread stands when it has not come back for a frame in time (-Dwfx.stall=ms). */
    private void watch(Thread sender) {
        Thread.ofPlatform().daemon().start(() -> {
            for (var told = 0L; !closed; ) {
                java.util.concurrent.locks.LockSupport.parkNanos(20_000_000);
                var since = asked;
                var ms = (System.nanoTime() - since) / 1_000_000;
                if (ms < STALL_MS || since == told) continue;
                told = since;
                Out.log("calls: sending stands still for " + ms + " ms, " + sender.getState() + "\n    at " + String.join("\n    at ", Arrays.stream(sender.getStackTrace()).limit(30).map(Object::toString).toList()));
            }
        });
    }

    /**
     * The next 60 ms to send. The microphone sets the beat, so that its clock and ours cannot drift apart; one that is a whole frame late is
     * silence, and so is everything before the app has connected.
     */
    @Override
    public AudioFrame takeAudio() throws InterruptedException {
        if (closed) return null;
        asked = System.nanoTime();
        if (!sending) {
            if (STALL_MS > 0) watch(Thread.currentThread());
            while (mic.size() > 1) mic.poll(); // it filled while nobody listened
            sending = true;
            last = System.nanoTime();
        }
        var frame = mic.poll(Math.max(0, last + 2 * FRAME_NS - System.nanoTime()), TimeUnit.NANOSECONDS);
        if (closed) return null;
        if (frame == null) {
            if (app != null) silences++;
            last += FRAME_NS;
        } else {
            last = System.nanoTime();
        }
        samples += SAMPLES;
        return new AudioFrame(frame == null || muted ? new short[SAMPLES] : frame, (samples - SAMPLES) * 125 / 2);
    }

    @Override
    public void packetArrived(int source, int sequence, long timestamp) {
        voice.arrived(source, sequence);
        heardAt = System.nanoTime();
        if (heard) return;
        heard = true;
        Thread.startVirtualThread(onVoice);
    }

    /** Frames come from the start of the call; the app gets them from the first moment the other side is heard. */
    @Override
    public void offerAudio(AudioFrame frame) {
        if (!heard || closed) return;
        for (var sample : frame.pcm()) {
            cut.putShort(sample);
            if (cut.hasRemaining()) continue;
            var full = cut.array().clone();
            cut.clear();
            if (app == null) continue;
            while (!speaker.offer(full)) if (speaker.poll() != null) speakerDropped++;
        }
    }

    /** What we and the network did to the sound so far, in the words of the Go connector's line. */
    String line() {
        return "connector sent %d silences for want of a microphone frame, dropped %d microphone and %d speaker frames; network %d voice packets, %d lost, %d late, %d doubled"
                .formatted(silences, micDropped, speakerDropped, voice.received, voice.lost, voice.late, voice.doubled);
    }

    @Override
    public void shutdown() {
        if (closed) return;
        closed = true;
        speaker.clear();
        speaker.offer(END);
        mic.offer(new short[SAMPLES]);
        try {
            door.close();
            if (app != null) app.close();
        } catch (IOException ignored) {
            // it is gone either way
        }
    }

    @Override
    public boolean isLiveCapture() { return false; } // the app's own; the engine shall not clean it a second time

    @Override
    public boolean keepsTime() { return true; }

    @Override
    public void writeAudio(AudioFrame frame) { }

    @Override
    public AudioFrame readAudio() { return null; }
}
