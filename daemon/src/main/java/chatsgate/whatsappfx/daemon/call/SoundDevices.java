package chatsgate.whatsappfx.daemon.call;

/**
 * Where a call's sound goes: the real devices ({@link JavaSound}), WAV files ({@link WavDevices}), or a stand-in in a test, which must
 * never open a microphone. {@code peer} is the other side as the connector knows it (its jid or LID), null when not known.
 */
public interface SoundDevices {

    PcmPort microphone(String callId, String peer) throws Exception;

    PcmPort speaker(String callId, String peer) throws Exception;

    /** For the log: which devices, by the names the settings use. */
    String describe();

    /** For the log: which devices a call with this peer gets. */
    default String describe(String peer) { return describe(); }
}
