package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;

/** The microphone or speaker of a quiet test call with no WAV set for it: silence at a microphone's pace, or nothing played. No device opens. */
final class SilentPort implements PcmPort {

    final NoDevice silence;

    SilentPort(boolean microphone) { silence = new NoDevice(microphone, "quiet test"); }

    @Override public void frame(byte[] pcm) throws IOException { silence.frame(pcm); }

    @Override public boolean test() { return true; }

    @Override public void close() { silence.close(); }
}
