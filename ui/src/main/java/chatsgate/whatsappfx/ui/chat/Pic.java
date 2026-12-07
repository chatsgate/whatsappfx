package chatsgate.whatsappfx.ui.chat;

import datapotter.datahelper.Data;

/**
 * What a picture, video or sticker message shows: the small JPEG WhatsApp carries inside the message (base64, as the journal holds
 * it, decoded only when drawn), and the file itself when it is on this machine and a format the window can draw. {@code w} and
 * {@code h} are the full picture's size, 0 when unknown. {@code state} is why the file is not here when that is known: "expired",
 * "failed" or "toolarge" (the index's media state, or what Show pictures found, PRP 0019).
 */
@Data
public final class Pic extends Pic_A {

    String kind;
    String thumb64;
    String file;
    int w;
    int h;
    String name;
    long size;
    String chat;
    String id;
    String state;

    boolean picture() {
        return "image".equals(kind) || "video".equals(kind) || "sticker".equals(kind);
    }

    /** A still picture Show pictures fetches: a photo or a sticker, never a video. */
    boolean still() {
        return "image".equals(kind) || "sticker".equals(kind);
    }
}
