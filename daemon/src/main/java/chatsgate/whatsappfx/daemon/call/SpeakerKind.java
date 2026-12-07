package chatsgate.whatsappfx.daemon.call;

import module java.base;

/**
 * Whether the speaker a call opened plays into the room, where the microphone hears it (with no echo cancelling yet, the other side
 * then hears itself): the system default is asked of Windows ({@link DefaultSpeaker}), a device opened by name goes by its name.
 * Unknown counts as the room.
 */
final class SpeakerKind {

    static final Pattern WORN = Pattern.compile("head ?phone|head ?set|ear ?phone|ear ?bud|buds|airpods|hands-?free|handset");

    private SpeakerKind() {}

    static boolean loudspeaker(String device, Supplier<Boolean> defaultWorn) {
        var name = device == null ? "" : device.toLowerCase(Locale.ROOT);
        if (SoundOpen.DEFAULT_NAMES.contains(name) || name.startsWith("primary sound ")) return !Boolean.TRUE.equals(defaultWorn.get());
        return !WORN.matcher(name).find();
    }
}
