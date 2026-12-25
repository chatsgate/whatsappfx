package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.*;

import module java.base;

/**
 * The microphones and speakers this PC has now, by the names the settings keep; the system default is not among them. Asking takes
 * the system some time: not on the FX thread.
 */
public final class SoundList {

    private SoundList() {}

    public static List<String> microphones() { return names(MixerDevice.all(TargetDataLine.class)); }

    public static List<String> speakers() { return names(MixerDevice.all(SourceDataLine.class)); }

    static List<String> names(List<? extends SoundDevice<?>> devices) {
        return devices.stream().filter(d -> !d.systemDefault()).map(SoundDevice::name).distinct().toList();
    }

    /** The playback device a setting names, for a sound that is not a call's; null for the system default, and when it is not connected. */
    public static Mixer.Info playback(String name) {
        if (SoundOpen.isDefault(name)) return null;
        return SoundOpen.named(name, MixerDevice.all(SourceDataLine.class)).stream().map(d -> d.mixer).filter(Objects::nonNull).map(Mixer::getMixerInfo).findFirst().orElse(null);
    }
}
