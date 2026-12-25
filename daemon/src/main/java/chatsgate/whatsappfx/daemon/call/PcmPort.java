package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;

/** One end of a call's sound, 60 ms at a time: a microphone fills the frame (blocking until it has), a speaker plays it. */
public interface PcmPort extends AutoCloseable {

    void frame(byte[] pcm) throws IOException;

    /** Something the person should know about this device (another one than asked for, or none at all); null when all is as asked. */
    default String notice() { return null; }

    /** A speaker that plays into the room (not headphones or a headset), where the microphone hears it: with no echo cancelling, an echo. */
    default boolean loudspeaker() { return false; }

    /** A stand-in of a test call (a WAV file, silence): it stays for the whole call, whatever devices are chosen meanwhile. */
    default boolean test() { return false; }

    /** One line of how the device behaved so far, for the log (null when there is nothing to say). */
    default String stats() { return null; }

    @Override
    void close();
}
