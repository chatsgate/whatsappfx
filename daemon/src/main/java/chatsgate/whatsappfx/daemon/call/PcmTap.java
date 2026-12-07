package chatsgate.whatsappfx.daemon.call;

/**
 * The decoded audio of a call, both ways, for a transcriber or a recorder: every 60 ms frame, 960 samples of 16 kHz mono
 * 16-bit. Runs on the media thread: copy what is needed and return, never block. A tap that throws is dropped.
 */
@FunctionalInterface
public interface PcmTap {

    int SAMPLE_RATE = 16_000, FRAME_SAMPLES = 960;

    void frame(String callId, PcmDirection direction, short[] samples, long nanoTime);
}
