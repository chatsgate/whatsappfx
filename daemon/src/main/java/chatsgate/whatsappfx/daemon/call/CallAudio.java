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

    final ConnectorCallSession call;
    final Socket socket;
    final PcmPort mic, speaker;
    final AtomicBoolean running = new AtomicBoolean(true);

    CallAudio(ConnectorCallSession call, Socket socket, PcmPort mic, PcmPort speaker) {
        this.call = call;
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
            var a = new CallAudio(call, socket, mic, speaker);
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

    void sendMicrophone() {
        var f = new byte[FRAME_BYTES];
        try {
            var out = socket.getOutputStream();
            while (running.get()) {
                mic.frame(f);
                if (call.muted()) Arrays.fill(f, (byte) 0);
                out.write(f);
                call.frame(PcmDirection.LOCAL, f);
            }
        } catch (Exception e) {
            if (running.get()) Log.info("call " + call.callId + ": microphone side stopped: " + e.getMessage());
        } finally {
            stop();
        }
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
        mic.close();
        speaker.close();
    }
}
