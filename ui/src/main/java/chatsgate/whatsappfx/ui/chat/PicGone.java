package chatsgate.whatsappfx.ui.chat;

/** WhatsApp no longer has the file of an attachment (its media expired on the server); asking again will not bring it back. */
final class PicGone extends IllegalStateException {

    PicGone() {
        super("WhatsApp no longer has this file");
    }
}
