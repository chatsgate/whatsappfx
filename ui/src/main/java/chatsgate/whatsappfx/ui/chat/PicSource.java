package chatsgate.whatsappfx.ui.chat;

import java.nio.file.Path;

/**
 * Where Show pictures gets a picture's file (PRP 0019): the connector through the index in the app ({@link ChatData#fileOf}), a fake in
 * the tests. {@link #fetch} blocks and runs off the FX thread; it throws {@link PicGone} when WhatsApp no longer has the file, anything
 * else when this try failed.
 */
interface PicSource {

    Path fetch(Pic p) throws Exception;

    /** Why no picture of this chat can be fetched now (not connected, attachments turned off for it), or null. Off the FX thread. */
    default String stop(String jid) {
        return null;
    }
}
