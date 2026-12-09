package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Paths2;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reads the chats' state (pinned, archived, unread, lists) whole, once per linked device: WhatsApp only sends changes afterwards, and the
 * first sync of a device reports nothing. A marker file says it was done; a failure (keys not here yet) is tried again at the next
 * connect or finished sync.
 */
final class AppStateOnce {

    private final AtomicBoolean running = new AtomicBoolean();

    static Path marker(String account) {
        return Paths2.account(account).resolve("chatstate.synced");
    }

    /** Blocks on the connector: never call from its reader thread. */
    void run(Hub hub) {
        var marker = marker(hub.account);
        if (Files.exists(marker) || !running.compareAndSet(false, true)) return;
        try {
            var reply = hub.connector.call("appstate.resync", Map.of(), 180);
            if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, "1");
        } catch (Exception e) {
            Log.warn("chat state not read yet, tried again later: " + e.getMessage());
        } finally {
            running.set(false);
        }
    }

    static void forget(String account) {
        try {
            Files.deleteIfExists(marker(account));
        } catch (IOException e) {
            Log.warn("could not reset the chat state marker: " + e.getMessage());
        }
    }
}
