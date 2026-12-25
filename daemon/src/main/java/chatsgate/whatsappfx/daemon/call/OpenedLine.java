package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.AudioFormat;

/** A line {@link SoundOpen} got open: on which device, in which format, and whether that is another device than the one asked for. */
final class OpenedLine<L> {

    final L line;
    final AudioFormat format;
    final String device;
    final boolean fallback;
    /** Why it is another device than the one asked for. */
    final String why;

    OpenedLine(L line, AudioFormat format, String device, boolean fallback) { this(line, format, device, fallback, "the system default would not open"); }

    OpenedLine(L line, AudioFormat format, String device, boolean fallback, String why) {
        this.why = why;
        this.line = line;
        this.format = format;
        this.device = device;
        this.fallback = fallback;
    }

    /** For the call window when the line is on another device than asked for: "Microphone: CABLE Output (... would not open)". */
    String notice(String what) {
        return fallback ? what + ": " + device + " (" + why + ")" : null;
    }

    String describe() {
        return "'" + device + "' at " + SoundOpen.label(format) + (format.getSampleRate() == PcmTap.SAMPLE_RATE && format.getChannels() == 1 ? "" : ", converted to and from 16 kHz mono");
    }
}
