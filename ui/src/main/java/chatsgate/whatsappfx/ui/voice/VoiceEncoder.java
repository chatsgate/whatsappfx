package chatsgate.whatsappfx.ui.voice;

import org.concentus.OpusApplication;
import org.concentus.OpusEncoder;
import org.concentus.OpusException;
import org.concentus.OpusSignal;

import module java.base;

/**
 * 16 kHz mono speech to an Ogg Opus voice note, as it is recorded: Opus from Concentus (a pure Java port of libopus, so no native
 * library and no ffmpeg), 20 ms packets at 24 kbit/s in voice mode, written by {@link OggOpus}. It also counts the length and keeps the
 * loudness for the {@link Waveform}.
 */
final class VoiceEncoder {

    static final int RATE = 16_000, FRAME = RATE / 50, BITRATE = 24_000, TO_48K = 48_000 / RATE;

    final OpusEncoder opus;
    final OggOpus ogg;
    final Waveform wave = new Waveform();
    final short[] held = new short[FRAME];
    final byte[] packet = new byte[1275];
    int count;
    long samples;

    VoiceEncoder(OutputStream out) throws IOException {
        try {
            opus = new OpusEncoder(RATE, 1, OpusApplication.OPUS_APPLICATION_VOIP);
        } catch (OpusException e) {
            throw new IOException("the Opus encoder did not start: " + e.getMessage(), e);
        }
        opus.setBitrate(BITRATE);
        opus.setSignalType(OpusSignal.OPUS_SIGNAL_VOICE);
        opus.setComplexity(10);
        ogg = new OggOpus(out, RATE, opus.getLookahead() * TO_48K);
    }

    /** The first {@code n} samples of {@code pcm}. */
    void write(short[] pcm, int n) throws IOException {
        for (var i = 0; i < n; i++) {
            held[count++] = pcm[i];
            if (count == FRAME) encode();
        }
        samples += n;
    }

    /** The rest, padded with silence to a whole packet; the file is complete after this. */
    void finish() throws IOException {
        if (count > 0) {
            Arrays.fill(held, count, FRAME, (short) 0);
            encode();
        }
        ogg.finish(samples * TO_48K);
    }

    void encode() throws IOException {
        wave.add(held, count);
        try {
            var n = opus.encode(held, 0, FRAME, packet, 0, packet.length);
            ogg.packet(Arrays.copyOf(packet, n), FRAME * TO_48K);
        } catch (OpusException e) {
            throw new IOException("Opus encoding failed: " + e.getMessage(), e);
        }
        count = 0;
    }

    long millis() { return samples * 1000 / RATE; }
}
