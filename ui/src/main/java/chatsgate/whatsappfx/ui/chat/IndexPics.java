package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Policy;

import java.nio.file.Path;

/**
 * The app's {@link PicSource}: a picture is fetched as a click on it fetches it ({@link ChatData#fileOf}: the connector downloads it
 * into the attachments folder and the index records it). Nothing is fetched while WhatsApp is not connected, or in a chat whose
 * attachments were turned off on purpose ({@code whatsappcli policy --set off}).
 */
final class IndexPics implements PicSource {

    final ChatData data;

    IndexPics(ChatData data) {
        this.data = data;
    }

    @Override
    public Path fetch(Pic p) throws Exception {
        return data.fileOf(p);
    }

    @Override
    public String stop(String jid) {
        var hub = data.hub;
        if (!hub.connector.alive()) return "WhatsApp is not connected";
        if ("off".equals(Policy.explicit(hub.index.db(), hub.account, jid))) return "attachments are turned off for this chat (whatsappcli policy)";
        return null;
    }
}
