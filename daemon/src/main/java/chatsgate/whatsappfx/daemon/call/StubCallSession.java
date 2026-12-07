package chatsgate.whatsappfx.daemon.call;

import static chatsgate.whatsappfx.daemon.call.CallPhase.*;

/** One pretend call of {@link StubCallEngine}. The timings are short so a test runs in seconds. */
final class StubCallSession extends CallSessionBase {

    final WavFrames local, remote;
    final long frameMs;

    StubCallSession(String callId, String chat, boolean video, boolean placed, WavFrames local, WavFrames remote, long frameMs) {
        super(callId, chat, video, placed ? CALLING : CONNECTING);
        this.local = local;
        this.remote = remote;
        this.frameMs = frameMs;
    }

    StubCallSession start() {
        Thread.ofVirtual().name("stub-call-" + callId).start(this::run);
        return this;
    }

    @Override
    public void hangup() {
        phase(ENDED, "hung up here");
    }

    void run() {
        try {
            if (phase == CALLING) step(RINGING, 800);
            if (phase == RINGING) step(CONNECTING, 2500);
            step(ACTIVE, 800);
            var silence = new short[PcmTap.FRAME_SAMPLES];
            var longest = Math.max(local == null ? 0 : local.frames(), remote == null ? 0 : remote.frames());
            for (var i = 0; phase == ACTIVE; i++) {
                var now = System.nanoTime();
                tap(PcmDirection.LOCAL, local != null && i < local.frames() && !muted ? local.frame(i) : silence, now);
                tap(PcmDirection.REMOTE, remote != null && i < remote.frames() ? remote.frame(i) : silence, now);
                if ((local != null || remote != null) && i >= longest + 20) { hangup(); break; }
                Thread.sleep(frameMs);
            }
        } catch (InterruptedException e) {
            phase(ENDED, "stopped");
        }
    }

    void step(CallPhase next, long afterMs) throws InterruptedException {
        Thread.sleep(afterMs);
        if (phase.live()) phase(next, null);
    }
}
