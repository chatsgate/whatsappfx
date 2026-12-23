package chatsgate.whatsappfx.ui.chat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What was written or attached in a chat and not sent, kept while the app runs (PRP 002G): it stays with ITS chat, so a half-written
 * message can never go to the next person opened, and it is there again on coming back, also after the window was closed.
 */
final class Drafts {

    /** {@code text} is the write box's own form of it (Compose.draft), null when it was empty. */
    record Draft(String text, List<Path> files) {}

    private static final Map<String, Draft> KEPT = new ConcurrentHashMap<>();

    private Drafts() {}

    static void keep(String account, String jid, String text, List<Path> files) {
        if (jid == null) return;
        if (text == null && files.isEmpty()) KEPT.remove(key(account, jid));
        else KEPT.put(key(account, jid), new Draft(text, List.copyOf(files)));
    }

    /** A text that could not be sent, back to a chat that is not open; what was written there since is kept rather than replaced. */
    static void back(String account, String jid, String text) {
        KEPT.putIfAbsent(key(account, jid), new Draft(text, List.of()));
    }

    /** The draft of this chat, handed over: it is in the write box from now on. */
    static Draft take(String account, List<String> jids) {
        Draft first = null;
        for (var j : jids) { // a person's two addresses: what was kept under either
            var d = KEPT.remove(key(account, j));
            if (first == null) first = d;
        }
        return first;
    }

    private static String key(String account, String jid) { return account + " " + jid; }
}
