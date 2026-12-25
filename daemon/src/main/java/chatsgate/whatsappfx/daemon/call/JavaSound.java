package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import javax.sound.sampled.*;

import module java.base;

/**
 * The PC's own microphone and speaker through javax.sound: no native code of ours, the same on Windows and macOS. A blank name is the
 * system default (on Windows the devices chosen in Sound settings); otherwise the devices whose name contains it. Each opens in a
 * format it takes ({@link SoundOpen}); the call's 16 kHz mono is converted to and from that ({@link MicFrames}, {@link Playout}).
 */
final class JavaSound implements SoundDevices {

    /** Asked each time a device opens: a choice made in the settings counts at once. */
    final Supplier<String> micName, speakerName;

    JavaSound(Supplier<String> micName, Supplier<String> speakerName) {
        this.micName = micName;
        this.speakerName = speakerName;
    }

    @Override
    public PcmPort microphone(String callId, String peer) throws Exception {
        var o = SoundOpen.open("microphone", micName.get(), MixerDevice.all(TargetDataLine.class), MicPort.BUFFER_FRAMES);
        Log.info("call " + callId + ": microphone " + o.describe());
        return new MicPort(o);
    }

    @Override
    public PcmPort speaker(String callId, String peer) throws Exception {
        var o = SoundOpen.open("speaker", speakerName.get(), MixerDevice.all(SourceDataLine.class), SpeakerPort.BUFFER_FRAMES);
        var room = SpeakerKind.loudspeaker(o.device, DefaultSpeaker::worn);
        Log.info("call " + callId + ": speaker " + o.describe() + (room ? ", plays into the room" : ", worn"));
        return new SpeakerPort(o, callId, room);
    }

    @Override
    public String describe() {
        return "microphone " + said(micName.get()) + ", speaker " + said(speakerName.get());
    }

    static String said(String name) { return SoundOpen.isDefault(name) ? "system default" : "'" + name + "'"; }
}
