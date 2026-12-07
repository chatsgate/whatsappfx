package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.*;

import module java.base;

/**
 * A javax.sound device for {@link SoundOpen}: the system default (no mixer: javax.sound picks it), or one mixer by name. On Windows
 * "Primary Sound Driver" and "Primary Sound Capture Driver" are DirectSound's names for the default, so they count as default too.
 */
final class MixerDevice<L extends DataLine> implements SoundDevice<L> {

    final String name;
    final boolean systemDefault;
    final Mixer mixer;
    final Class<L> kind;

    MixerDevice(String name, boolean systemDefault, Mixer mixer, Class<L> kind) {
        this.name = name;
        this.systemDefault = systemDefault;
        this.mixer = mixer;
        this.kind = kind;
    }

    @Override public String name() { return name; }
    @Override public boolean systemDefault() { return systemDefault; }

    @Override
    public L open(AudioFormat format, int bufferBytes) throws Exception {
        var info = new DataLine.Info(kind, format);
        var line = kind.cast(mixer == null ? AudioSystem.getLine(info) : mixer.getLine(info));
        try {
            switch (line) {
                case SourceDataLine s -> s.open(format, bufferBytes);
                case TargetDataLine t -> t.open(format, bufferBytes);
                default -> throw new LineUnavailableException("not a playback or capture line: " + line);
            }
            return line;
        } catch (Exception e) {
            line.close();
            throw e;
        }
    }

    /** The system default, then every mixer that has such lines, in the system's order. */
    static <L extends DataLine> List<MixerDevice<L>> all(Class<L> kind) {
        var list = new ArrayList<MixerDevice<L>>();
        list.add(new MixerDevice<>("system default", true, null, kind));
        for (var mi : AudioSystem.getMixerInfo()) {
            var m = AudioSystem.getMixer(mi);
            if (SoundOpen.FORMATS.stream().noneMatch(f -> m.isLineSupported(new DataLine.Info(kind, f)))) continue;
            list.add(new MixerDevice<>(mi.getName(), mi.getName().startsWith("Primary Sound "), m, kind));
        }
        return list;
    }
}
