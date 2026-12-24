package chatsgate.whatsappfx.ui.chat;

import module java.base;

/** What the AI pane held for a chat, kept while the app runs, as {@link Drafts} keeps the write box: a draft stays with ITS chat and never shows in another. */
final class AiDrafts {

    /** {@code write}: "Write with me"; {@code before}: the draft that the last one replaced; {@code said}: the pane's last line. */
    record Kept(boolean write, String prompt, String draft, String before, String said) {}

    static final Kept NONE = new Kept(false, "", "", null, "");
    private static final Map<String, Kept> KEPT = new ConcurrentHashMap<>();

    private AiDrafts() {}

    static void keep(String account, String jid, Kept k) {
        if (jid == null) return;
        if (k.equals(NONE)) KEPT.remove(account + " " + jid);
        else KEPT.put(account + " " + jid, k);
    }

    /** A text that could not be sent, back to a chat that is no longer open; what was drafted there since is kept rather than replaced. */
    static void back(String account, String jid, String text) {
        KEPT.merge(account + " " + jid, new Kept(false, "", text, null, "Not sent: the text is here again."), (now, sent) ->
                now.draft().isBlank() ? new Kept(now.write(), now.prompt(), sent.draft(), now.before(), sent.said()) : now);
    }

    /** Handed over: it is in the pane from now on. Kept under either address of the person. */
    static Kept take(String account, List<String> jids) {
        Kept first = null;
        for (var j : jids) {
            var k = KEPT.remove(account + " " + j);
            if (first == null) first = k;
        }
        return first == null ? NONE : first;
    }
}
