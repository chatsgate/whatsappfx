package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.AudioFormat;

/** A microphone or speaker as {@link SoundOpen} sees it: a name, whether it is the system default, and a line opened on it in a format. */
interface SoundDevice<L> {

    String name();

    boolean systemDefault();

    /** The line, open in {@code format} with a buffer of {@code bufferBytes}; throws when the device refuses that format. */
    L open(AudioFormat format, int bufferBytes) throws Exception;
}
