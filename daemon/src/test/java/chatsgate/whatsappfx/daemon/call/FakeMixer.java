package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.LineUnavailableException;

import module java.base;

/** A stand-in sound device for {@link SoundOpen}: it takes only the formats it is given (as "48 kHz mono"), and notes every try in {@code tried}. */
final class FakeMixer implements SoundDevice<String> {

    final String name;
    final boolean systemDefault;
    final Set<String> takes;
    final List<String> tried;

    FakeMixer(List<String> tried, String name, boolean systemDefault, String... takes) {
        this.tried = tried;
        this.name = name;
        this.systemDefault = systemDefault;
        this.takes = Set.of(takes);
    }

    @Override public String name() { return name; }
    @Override public boolean systemDefault() { return systemDefault; }

    @Override
    public String open(AudioFormat format, int bufferBytes) throws Exception {
        var what = name + " @ " + SoundOpen.label(format);
        tried.add(what);
        if (!takes.contains(SoundOpen.label(format))) throw new LineUnavailableException("line with format " + format + " not supported.");
        if (bufferBytes != MicFrames.bytesPerFrame(format) * 4) throw new IllegalStateException("buffer " + bufferBytes);
        return what;
    }
}
