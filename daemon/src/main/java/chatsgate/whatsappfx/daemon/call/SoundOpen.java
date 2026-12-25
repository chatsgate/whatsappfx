package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;
import javax.sound.sampled.AudioFormat;

import module java.base;

/**
 * Opens a microphone or speaker in a format it takes: 16 kHz first (no conversion), then 48 and 44.1 kHz, mono before stereo, all
 * 16-bit. A blank name (or "default") is the system default, then, when that will not open (on Windows a second call on one PC
 * finds the default microphone taken), the other devices in the system's order, said in the notice. A name is a device's name or part
 * of it; when that device is not connected or will not open, the default and then the others stand in, said in the notice too. When
 * nothing opens, the error lists the formats and devices tried.
 */
final class SoundOpen {

    static final List<AudioFormat> FORMATS = List.of(pcm(16000, 1), pcm(16000, 2), pcm(48000, 1), pcm(48000, 2), pcm(44100, 1), pcm(44100, 2));
    static final Set<String> DEFAULT_NAMES = Set.of("", "default", "system default");

    private SoundOpen() {}

    static AudioFormat pcm(float rate, int channels) { return new AudioFormat(rate, 16, channels, true, false); }

    static <L> OpenedLine<L> open(String what, String name, List<? extends SoundDevice<L>> devices, int bufferFrames) throws IOException {
        var byDefault = isDefault(name);
        var asked = byDefault ? devices.stream().filter(SoundDevice::systemDefault).toList() : named(name, devices);
        var why = byDefault ? "the system default would not open" : "'" + name.strip() + "' " + (asked.isEmpty() ? "is not connected" : "would not open");
        if (asked.isEmpty() && !byDefault) Log.warn("no " + what + " named like '" + name + "'; there are: " + names(devices));
        var order = new LinkedHashSet<SoundDevice<L>>(asked);
        devices.stream().filter(SoundDevice::systemDefault).forEach(order::add);
        order.addAll(devices);
        var errors = new LinkedHashMap<String, String>();
        for (var d : order) {
            for (var f : FORMATS) {
                try {
                    return new OpenedLine<>(d.open(f, MicFrames.bytesPerFrame(f) * bufferFrames), f, d.name(), !asked.contains(d), why);
                } catch (Exception e) {
                    errors.put(d.name(), e.getMessage() == null ? e.toString() : e.getMessage());
                }
            }
        }
        var said = errors.entrySet().stream().limit(3).map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining("; "));
        throw new IOException("the " + what + " did not open: tried " + FORMATS.stream().map(SoundOpen::label).collect(Collectors.joining(", "))
                + " (16-bit) on " + (order.isEmpty() ? "no device at all" : names(List.copyOf(order))) + (said.isEmpty() ? "" : "; " + said));
    }

    static boolean isDefault(String name) { return DEFAULT_NAMES.contains(name == null ? "" : name.strip().toLowerCase(Locale.ROOT)); }

    /** The devices of exactly this name, else those whose name contains it. */
    static <D extends SoundDevice<?>> List<D> named(String name, List<D> devices) {
        var wanted = name.strip().toLowerCase(Locale.ROOT);
        var exact = devices.stream().filter(d -> d.name().strip().toLowerCase(Locale.ROOT).equals(wanted)).toList();
        return exact.isEmpty() ? devices.stream().filter(d -> d.name().toLowerCase(Locale.ROOT).contains(wanted)).toList() : exact;
    }

    static String names(List<? extends SoundDevice<?>> devices) {
        return devices.stream().map(SoundDevice::name).collect(Collectors.joining(" | "));
    }

    static String label(AudioFormat f) {
        var r = f.getSampleRate() / 1000;
        return (r == Math.round(r) ? String.valueOf(Math.round(r)) : String.valueOf(r)) + " kHz " + (f.getChannels() == 1 ? "mono" : f.getChannels() == 2 ? "stereo" : f.getChannels() + " channels");
    }
}
