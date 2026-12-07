package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.scene.Node;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A chat's round picture for windows outside the chats window (the call window): the same avatar, fed by one picture loader per
 * number that lives as long as the app, so a call window opened and closed many times does not start a loader each time.
 */
public final class Portrait {

    private static final Map<String, Pictures> LOADERS = new ConcurrentHashMap<>();

    private Portrait() {}

    /** FX thread. The silhouette at once, the picture when it is there. */
    public static Node of(Hub hub, String jid, double size) {
        var pictures = LOADERS.computeIfAbsent(hub.account, k -> new Pictures(hub));
        return new Avatar(size, pictures).set(null, jid, jid != null && jid.endsWith("@g.us"));
    }
}
