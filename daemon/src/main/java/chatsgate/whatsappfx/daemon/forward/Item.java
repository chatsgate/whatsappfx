package chatsgate.whatsappfx.daemon.forward;

import datapotter.datahelper.Data;

/**
 * One message picked to be forwarded, as it reads now (an edit applied): what kind it is, the body to send, how often it was
 * forwarded before it reached us, why it cannot go when it cannot, and what is known of its attachment.
 */
@Data
public final class Item extends Item_A {

    String id;
    String chat;
    long ts;
    boolean fromMe;
    /** text, image, video, audio, document, sticker, contact or location. */
    String kind;
    /** The words, for showing what is being forwarded; may be empty. */
    String text;
    /** The message content as the journal holds it (protojson, proto names, as JSON text), with an edit applied. */
    String body;
    /** WhatsApp's forwarding score of the message as it reached us: 0 not forwarded, 5 and over "forwarded many times". */
    int score;
    /** Why it cannot be forwarded, or null when it can. */
    String refused;
    /** The attachment's keys are in the body: it can be forwarded without uploading the file again. */
    boolean keys;
    /** none, queued, done, expired, failed, toolarge: what the index knows of the attachment. */
    String mediaState;
    /** A copy of the attachment on this PC (the filed download, or the file we sent it from), or null. */
    String local;
    long size;

    public boolean media() {
        return switch (kind == null ? "" : kind) {
            case "image", "video", "audio", "document", "sticker" -> true;
            default -> false;
        };
    }
}
