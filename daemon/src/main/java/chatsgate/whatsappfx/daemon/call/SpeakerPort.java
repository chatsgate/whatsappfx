package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import javax.sound.sampled.SourceDataLine;

/**
 * The speaker (headphones, for now: there is no echo cancelling yet), in whatever format it opened. Frames go through a
 * {@link Playout} on a thread of its own, which writes at the device's pace; {@link #frame} never blocks the socket.
 */
final class SpeakerPort implements PcmPort {

    static final int BUFFER_FRAMES = 6;

    final SourceDataLine line;
    final Playout playout;
    final Thread thread;
    final String callId, notice;
    final boolean loudspeaker;

    SpeakerPort(OpenedLine<SourceDataLine> o, String callId, boolean loudspeaker) {
        line = o.line;
        this.callId = callId;
        this.loudspeaker = loudspeaker;
        notice = o.notice("Speaker");
        playout = new Playout(o.format, (b, n) -> line.write(b, 0, n), () -> Math.max(0, line.getBufferSize() - line.available()));
        line.start();
        thread = Thread.ofPlatform().daemon().priority(Thread.MAX_PRIORITY).name("call-playout-" + callId).start(this::play);
    }

    void play() {
        try {
            playout.run();
        } catch (Exception e) {
            if (!playout.closed) Log.info("call " + callId + ": speaker stopped: " + e.getMessage());
        }
    }

    @Override
    public void frame(byte[] pcm) {
        playout.offer(pcm);
    }

    @Override
    public String stats() { return playout.levels(); }

    @Override
    public String notice() { return notice; }

    @Override
    public boolean loudspeaker() { return loudspeaker; }

    @Override
    public void close() {
        if (playout.closed) return;
        playout.close();
        line.stop();
        line.flush();
        try {
            thread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        line.close();
        Log.info("call " + callId + ": speaker closed (" + playout.counts() + ")");
    }
}
