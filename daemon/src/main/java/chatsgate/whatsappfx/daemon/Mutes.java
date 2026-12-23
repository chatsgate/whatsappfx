package chatsgate.whatsappfx.daemon;

import com.arcadedb.database.Database;

/**
 * Whether a chat is muted now. WhatsApp gives the end of a mute in seconds (history sync) or milliseconds (a mute set later, from
 * app state); 0 is not muted, a negative value (the -1 of "always", also as an unsigned 64-bit number) is muted for good.
 */
public final class Mutes {

    static final long MS_FROM = 100_000_000_000L;

    private Mutes() {}

    public static boolean muted(Long end, long nowSeconds) {
        if (end == null || end == 0) return false;
        if (end < 0) return true;
        return (end >= MS_FROM ? end / 1000 : end) > nowSeconds;
    }

    /** An index read: not on the FX thread. */
    public static boolean muted(Hub hub, String chat) {
        if (chat == null) return false;
        return muted(end(hub.index.db(), hub.account, chat), System.currentTimeMillis() / 1000);
    }

    /** The end of the chat's mute, from the first of its person's addresses that has one stored. */
    static Long end(Database db, String account, String chat) {
        for (var jid : Pairs.chat(db, account, chat)) {
            var c = ChatStates.find(db, account, jid);
            if (c != null && c.muteEndTime() != null) return c.muteEndTime();
        }
        return null;
    }
}
