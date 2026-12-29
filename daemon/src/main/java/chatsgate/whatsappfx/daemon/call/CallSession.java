package chatsgate.whatsappfx.daemon.call;

import java.util.function.Consumer;

/** One call answered or placed from this PC, whatever engine carries it. */
public interface CallSession {

    String callId();

    String chat();

    /** The other side as the engine that carries the call knows it; may differ from {@link #chat()} (a LID), null when not known. */
    default String peer() { return chat(); }

    boolean video();

    CallPhase phase();

    /** Why it ended (hung up here, the other side hung up, no answer, failed: ...); null while it lasts. */
    String endReason();

    /** When it became active, epoch milliseconds; 0 before. */
    long activeSince();

    boolean muted();

    /** What the person should know about this PC's sound in the call (no microphone, no speaker, another device), a line each; null when none. */
    default String soundNotice() { return null; }

    /** Only the devices that opened, but not the ones asked for ("Microphone: CABLE Output (... would not open)"), a line each; null when none. */
    default String otherDevice() { return null; }

    /** One line when the sound plays into the room (not headphones), where the microphone hears it and there is no echo cancelling; null otherwise. */
    default String echoHint() { return null; }

    default boolean noMicrophone() { return false; }

    default boolean noSpeaker() { return false; }

    /** Another microphone (or speaker) was chosen in the settings: a call with its sound open moves to it at once. Not on the FX thread. */
    default void deviceChosen(boolean microphone) {}

    void mute(boolean on);

    void hangup();

    /** Called on any thread after every change of phase or mute. */
    void onChange(Consumer<CallSession> listener);

    /** A window that closed is not told any more, and is not held by the call. */
    default void offChange(Consumer<CallSession> listener) {}

    void addTap(PcmTap tap);

    void removeTap(PcmTap tap);
}
