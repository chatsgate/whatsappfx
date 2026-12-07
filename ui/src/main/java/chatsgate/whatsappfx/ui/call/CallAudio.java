package chatsgate.whatsappfx.ui.call;

/**
 * The call's recorded sound, as the call window shows it: the always-on "Audio recorded" pill while it is recorded, the file on the
 * ended screen, and Delete audio, which removes the sound and never the transcript. {@link RecordedAudio} is the real one.
 */
public interface CallAudio {

    /** The sound of this call is being (or was) recorded. */
    boolean recording();

    /** The audio file's name once filed after the call; null before, and after deleting. */
    String file();

    boolean deleted();

    /** Removes the audio, keeps the transcript; false when there was nothing to remove (yet). Not on the FX thread. */
    boolean delete();

    CallAudio NONE = new CallAudio() {
        @Override public boolean recording() { return false; }
        @Override public String file() { return null; }
        @Override public boolean deleted() { return false; }
        @Override public boolean delete() { return false; }
    };
}
