package chatsgate.whatsappfx.ui.call;

/** A recorded call for the preview: a made-up file name, deleted on the second press. */
final class PreviewAudio implements CallAudio {

    volatile boolean deleted;
    volatile int deletes;

    @Override public boolean recording() { return true; }
    @Override public String file() { return deleted ? null : "20261206_1841_ab12cd34_call-Asha.opus"; }
    @Override public boolean deleted() { return deleted; }

    @Override
    public boolean delete() {
        deletes++;
        deleted = true;
        return true;
    }
}
