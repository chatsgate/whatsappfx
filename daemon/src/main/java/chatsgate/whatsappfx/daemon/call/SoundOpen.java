package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.AudioFormat;

import module java.base;

/**
 * Opens a microphone or speaker in a format it takes: 16 kHz first (no conversion), then 48 and 44.1 kHz, mono before stereo, all
 * 16-bit. A blank name (or "default") is the system default, then, when that will not open (on Windows a second call on one PC
 * finds the default microphone taken), the other devices in the system's order, said in the notice. A name is part of a device
 * name, and only devices so named are tried. When nothing opens, the error lists the formats and devices tried.
 */
final class SoundOpen {

    static final List<AudioFormat> FORMATS = List.of(pcm(16000, 1), pcm(16000, 2), pcm(48000, 1), pcm(48000, 2), pcm(44100, 1), pcm(44100, 2));
    static final Set<String> DEFAULT_NAMES = Set.of("", "default", "system default");

    private SoundOpen() {}

    static AudioFormat pcm(float rate, int channels) { return new AudioFormat(rate, 16, channels, true, false); }

    static <L> OpenedLine<L> open(String what, String name, List<? extends SoundDevice<L>> devices, int bufferFrames) throws IOException {
        var wanted = name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
        var byDefault = DEFAULT_NAMES.contains(wanted);
        var order = new ArrayList<SoundDevice<L>>();
        if (byDefault) {
            devices.stream().filter(SoundDevice::systemDefault).forEach(order::add);
            devices.stream().filter(d -> !d.systemDefault()).forEach(order::add);
        } else {
            devices.stream().filter(d -> d.name().toLowerCase(Locale.ROOT).contains(wanted)).forEach(order::add);
            if (order.isEmpty()) throw new IOException("no " + what + " named like '" + name + "'; there are: " + names(devices));
        }
        var errors = new LinkedHashMap<String, String>();
        for (var d : order) {
            for (var f : FORMATS) {
                try {
                    return new OpenedLine<>(d.open(f, MicFrames.bytesPerFrame(f) * bufferFrames), f, d.name(), byDefault && !d.systemDefault());
                } catch (Exception e) {
                    errors.put(d.name(), e.getMessage() == null ? e.toString() : e.getMessage());
                }
            }
        }
        var said = errors.entrySet().stream().limit(3).map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining("; "));
        throw new IOException("the " + what + " did not open: tried " + FORMATS.stream().map(SoundOpen::label).collect(Collectors.joining(", "))
                + " (16-bit) on " + (order.isEmpty() ? "no device at all" : names(order)) + (said.isEmpty() ? "" : "; " + said));
    }

    static String names(List<? extends SoundDevice<?>> devices) {
        return devices.stream().map(SoundDevice::name).collect(Collectors.joining(" | "));
    }

    static String label(AudioFormat f) {
        var r = f.getSampleRate() / 1000;
        return (r == Math.round(r) ? String.valueOf(Math.round(r)) : String.valueOf(r)) + " kHz " + (f.getChannels() == 1 ? "mono" : f.getChannels() == 2 ? "stereo" : f.getChannels() + " channels");
    }
}
