package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import module java.base;

/**
 * A call's sound through WAV files instead of the sound card, so calls can be tried with no one at the PC: the microphone plays a
 * WAV over and over ({@link WavMicPort}), the speaker records what the other side says ({@link WavSpeakerPort}). The settings
 * {@code callMicWav} / {@code callSpeakerWav} (or WHATSAPPFX_CALL_MIC_WAV / WHATSAPPFX_CALL_SPEAKER_WAV) name the files, with
 * {account} and {callid} filled in. One left blank is the real device.
 *
 * <p>Only for a call between this app's own numbers ({@link OwnNumbers}): a call with anyone else gets the real devices, so a test
 * setting left behind can never play a recorded voice to a real person.
 */
final class WavDevices implements SoundDevices {

    final String micPattern, speakerPattern, account;
    final Predicate<String> own;
    final SoundDevices real;
    final Set<String> warned = ConcurrentHashMap.newKeySet();

    WavDevices(String micPattern, String speakerPattern, String account, Predicate<String> own, SoundDevices real) {
        this.micPattern = micPattern;
        this.speakerPattern = speakerPattern;
        this.account = account;
        this.own = own;
        this.real = real;
    }

    static SoundDevices of(String mic, String speaker, String account, Predicate<String> own, SoundDevices real) {
        return mic.isBlank() && speaker.isBlank() ? real : new WavDevices(mic, speaker, account, own, real);
    }

    @Override
    public PcmPort microphone(String callId, String peer) throws Exception {
        return micPattern.isBlank() || !testCall(callId, peer) ? real.microphone(callId, peer) : WavMicPort.open(path(micPattern, callId));
    }

    @Override
    public PcmPort speaker(String callId, String peer) throws Exception {
        return speakerPattern.isBlank() || !testCall(callId, peer) ? real.speaker(callId, peer) : WavSpeakerPort.open(path(speakerPattern, callId));
    }

    boolean testCall(String callId, String peer) {
        if (own.test(peer)) return true;
        if (warned.add(String.valueOf(callId)))
            Log.warn("call " + callId + ": the WAV test ports are set, but the other side is not one of this app's own numbers: the real microphone and speaker are used");
        return false;
    }

    Path path(String pattern, String callId) {
        return Path.of(pattern.replace("{account}", account).replace("{callid}", callId == null ? "call" : callId));
    }

    @Override
    public String describe() {
        return files() + " for calls between this app's own numbers, the devices for every other call (" + real.describe() + ")";
    }

    @Override
    public String describe(String peer) {
        return own.test(peer) ? files() + (micPattern.isBlank() || speakerPattern.isBlank() ? " (" + real.describe() + ")" : "")
                : real.describe() + ", not the WAV test ports: the other side is not one of this app's own numbers";
    }

    String files() {
        return "microphone " + (micPattern.isBlank() ? "device" : "file " + micPattern) + ", speaker " + (speakerPattern.isBlank() ? "device" : "file " + speakerPattern);
    }
}
