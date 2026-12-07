package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.model.WaChat;

import static datapotter.arcadedbhelper.Query.query;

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
        var c = query(hub.index.db(), WaChat.TYPEDEF).eq(WaChat.$key, WaChat.keyOf(hub.account, chat)).firstOrNull();
        return c != null && muted(c.muteEndTime(), System.currentTimeMillis() / 1000);
    }
}
