package chatsgate.whatsappfx.ui.voice;

import module java.base;

/**
 * A finished recording: the Ogg Opus file, how long it is, and the 64 bars WhatsApp draws for it. A record (not {@code @Data}, which takes
 * neither a Path nor a byte array) holding a checked value: at least a second, exactly 64 bars, its own copy of them.
 */
public record VoiceNote(Path file, long millis, int seconds, byte[] waveform) {

    public VoiceNote {
        if (seconds < 1) throw new IllegalArgumentException("a voice note is at least a second: " + seconds);
        if (waveform.length != Waveform.BARS) throw new IllegalArgumentException("WhatsApp takes 64 bars, not " + waveform.length);
        waveform = waveform.clone();
    }

    @Override public byte[] waveform() { return waveform.clone(); }
}
