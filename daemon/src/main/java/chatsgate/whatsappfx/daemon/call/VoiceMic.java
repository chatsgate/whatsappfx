package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import javax.sound.sampled.TargetDataLine;

/**
 * The microphone for a voice message (PRP 0017), opened the way a call opens it ({@link SoundOpen}: the calls' microphone setting, else
 * the system default, then the other devices) and read as a call reads it: 60 ms frames of 16 kHz mono 16-bit ({@link MicPort}).
 * Opened only when the person pressed record; closing the port closes the device.
 */
public final class VoiceMic {

    private VoiceMic() {}

    /** {@code name}: part of a device name, or blank for the system default. */
    public static PcmPort open(String name) throws Exception {
        var o = SoundOpen.open("microphone", name, MixerDevice.all(TargetDataLine.class), MicPort.BUFFER_FRAMES);
        Log.info("voice message: microphone " + o.describe());
        return new MicPort(o);
    }
}
