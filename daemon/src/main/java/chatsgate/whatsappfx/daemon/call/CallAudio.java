package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import module java.base;

/**
 * The sound of one call, between this PC's devices and the connector's per-call audio socket (protocol in the connector's
 * callengine_audio.go: the token and a newline, then bare 1920-byte frames of 16 kHz mono 16-bit little-endian PCM, 60 ms each).
 * The microphone frame is silenced here while muted, before it is sent and before it is tapped; the connector silences it too.
 * Two platform threads, because both devices block in native code; either one stopping stops the call's sound.
 */
final class CallAudio {

    static final int FRAME_BYTES = PcmTap.FRAME_SAMPLES * 2;
    static final long CHECK_NS = 20_000_000_000L;
    static final double EXACT_FPS = (double) PcmTap.SAMPLE_RATE / PcmTap.FRAME_SAMPLES;

    static final int MIC_LOST_MAX = 3;

    final ConnectorCallSession call;
    final SoundDevices devices;
    final Socket socket;
    final ReentrantLock choosing = new ReentrantLock();
    volatile PcmPort mic, speaker;
    final AtomicBoolean running = new AtomicBoolean(true);

    CallAudio(ConnectorCallSession call, SoundDevices devices, Socket socket, PcmPort mic, PcmPort speaker) {
        this.call = call;
        this.devices = devices;
        this.socket = socket;
        this.mic = mic;
        this.speaker = speaker;
    }

    /** {@code warm} is the speaker opened while the call rang ({@link WarmSpeakers}), or null to open one now. */
    static CallAudio start(ConnectorCallSession call, SoundDevices devices, CompletableFuture<PcmPort> warm, int port, String token) throws Exception {
        Socket socket = null;
        try {
            socket = new Socket(InetAddress.getLoopbackAddress(), port);
            socket.setTcpNoDelay(true);
            socket.getOutputStream().write((token + "\n").getBytes(StandardCharsets.US_ASCII));
            var speaker = port(call.callId, false, () -> warm != null ? warm.get(10, TimeUnit.SECONDS) : devices.speaker(call.callId, call.peer));
            var mic = port(call.callId, true, () -> devices.microphone(call.callId, call.peer));
            var a = new CallAudio(call, devices, socket, mic, speaker);
            call.sound(mic, speaker);
            Thread.ofPlatform().daemon().priority(Thread.MAX_PRIORITY).name("call-mic-" + call.callId).start(a::sendMicrophone);
            Thread.ofPlatform().daemon().priority(Thread.MAX_PRIORITY).name("call-speaker-" + call.callId).start(a::playOtherSide);
            Log.info("call " + call.callId + ": sound open (" + devices.describe(call.peer) + ")");
            return a;
        } catch (Exception e) {
            if (socket != null) socket.close();
            if (warm != null) warm.thenAccept(PcmPort::close);
            throw e;
        }
    }

    /** The device, or a stand-in when it will not open: a call without a microphone or speaker goes on, and the window says so. */
    static PcmPort port(String callId, boolean microphone, Callable<PcmPort> open) {
        try {
            return open.call();
        } catch (Exception e) {
            var cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
            var why = cause.getMessage() == null ? cause.toString() : cause.getMessage();
            Log.warn("call " + callId + ": " + (microphone ? "no microphone" : "no speaker") + ", the call goes on: " + why);
            return new NoDevice(microphone, why);
        }
    }

    /**
     * Moves the call to the microphone or speaker the settings name now: the new one opens first, then the old one closes. When the
     * new one will not open, the old one stays, unless it is {@code broken}. A test call keeps its stand-ins.
     */
    void reopen(boolean microphone, boolean broken) {
        choosing.lock();
        try {
            var was = microphone ? mic : speaker;
            if (!running.get() || was.test()) return;
            var now = port(call.callId, microphone, () -> microphone ? devices.microphone(call.callId, call.peer) : devices.speaker(call.callId, call.peer));
            var keep = now instanceof NoDevice && !broken && !(was instanceof NoDevice);
            synchronized (this) {
                if (keep || !running.get()) {
                    now.close();
                    return;
                }
                if (microphone) mic = now;
                else speaker = now;
            }
            was.close();
            Log.info("call " + call.callId + ": " + (microphone ? "microphone" : "speaker") + (broken ? " was lost, opened again" : " changed") + " (" + devices.describe(call.peer) + ")");
            call.sound(mic, speaker);
        } finally {
            choosing.unlock();
        }
    }

    /** The next frame of whichever microphone the call has now; one that fails (unplugged) is opened again, or replaced, a few times. */
    void microphoneFrame(byte[] f) throws IOException {
        for (var lost = 0; ; ) {
            var m = mic;
            try {
                m.frame(f);
                return;
            } catch (IOException | RuntimeException e) {
                if (!running.get()) throw e;
                if (m != mic) continue;
                if (lost++ >= MIC_LOST_MAX) throw e;
                reopen(true, true);
                if (m == mic) throw e;
            }
        }
    }

    void sendMicrophone() {
        var f = new byte[FRAME_BYTES];
        try {
            var out = socket.getOutputStream();
            var begun = System.nanoTime();
            var next = begun + CHECK_NS;
            var count = 0L;
            while (running.get()) {
                microphoneFrame(f);
                if (call.muted()) Arrays.fill(f, (byte) 0);
                out.write(f);
                call.frame(PcmDirection.LOCAL, f);
                count++;
                var now = System.nanoTime();
                if (now >= next) {
                    soundCheck(count, now - begun);
                    next += CHECK_NS;
                }
            }
        } catch (Exception e) {
            if (running.get()) Log.info("call " + call.callId + ": microphone side stopped: " + e.getMessage());
        } finally {
            stop();
        }
    }

    /**
     * One log line every {@link #CHECK_NS} of how the two devices are doing, so a call that sounded poor can be told apart from the
     * log alone: a microphone whose frames come faster or slower than {@link #EXACT_FPS} runs at another rate than it was opened at,
     * a buffer near full lost samples, a speaker whose cushion falls below 40 ms fills gaps, one that would hold over 420 ms drops frames.
     * The connector adds what it and the network did (its soundLine, at most 5 s old): silences sent for want of a microphone frame,
     * and voice packets lost, late or doubled on the way.
     * The recording and the transcript are made from the frames before and after the devices, so they cannot show any of this.
     */
    void soundCheck(long frames, long nanos) {
        Log.info(String.format(Locale.ROOT, "call %s: sound check: microphone %.2f frames/s (exact is %.2f), %s; speaker %s; %s", call.callId,
                frames * 1e9 / nanos, EXACT_FPS, Objects.toString(mic.stats(), "no figures"), Objects.toString(speaker.stats(), "no figures"),
                Objects.toString(call.connectorSound, "no figures from the connector")));
    }

    void playOtherSide() {
        var f = new byte[FRAME_BYTES];
        try {
            var in = socket.getInputStream();
            while (running.get() && in.readNBytes(f, 0, FRAME_BYTES) == FRAME_BYTES) {
                speaker.frame(f);
                call.frame(PcmDirection.REMOTE, f);
            }
        } catch (Exception e) {
            if (running.get()) Log.info("call " + call.callId + ": speaker side stopped: " + e.getMessage());
        } finally {
            stop();
        }
    }

    void stop() {
        if (!running.compareAndSet(true, false)) return;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
        synchronized (this) {
            mic.close();
            speaker.close();
        }
    }
}
