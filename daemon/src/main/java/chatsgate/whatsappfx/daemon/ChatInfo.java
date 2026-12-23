package chatsgate.whatsappfx.daemon;

import module java.base;

/**
 * What the gate needs to know about a chat id: its name for the window, and what kind it is. Each answer is remembered for ten
 * minutes, or until the contacts were read again; a name changing within that is harmless, a kind never changes.
 */
public final class ChatInfo {

    public record Info(String jid, String name, ChatKind kind) {}

    private record Held(Info info, long at) {}

    private static final long KEEP_MS = 10 * 60_000L;
    private static final Map<String, Held> held = new ConcurrentHashMap<>();

    private ChatInfo() {}

    public static Info of(Hub hub, String jid) {
        if (jid == null || jid.isBlank()) return new Info(null, null, ChatKind.NONE);
        var key = hub.account + "|" + jid;
        var h = held.get(key);
        if (h != null && System.currentTimeMillis() - h.at() < KEEP_MS) return h.info();
        var info = look(hub, jid);
        held.put(key, new Held(info, System.currentTimeMillis()));
        return info;
    }

    private static Info look(Hub hub, String jid) {
        String name = null, pn = null;
        try {
            var c = JoinedChats.one(hub.index.db(), hub.account, jid);
            name = c.get("name") == null ? null : c.get("name").toString();
            pn = Pairs.number(hub.index.db(), hub.account, jid);
        } catch (RuntimeException e) {
            // The index not answering must not make a request unaskable; fall back to the shape of the id.
        }
        var own = hub.ownUser();
        var self = own != null && (own.equals(user(jid)) || own.equals(user(pn)));
        return new Info(jid, name, ChatKind.of(jid, self));
    }

    /** The names of this number changed. */
    static void forget(String account) {
        held.keySet().removeIf(k -> k.startsWith(account + "|"));
    }

    static String user(String jid) {
        if (jid == null) return null;
        var u = jid.split("[:@]")[0];
        return u.isBlank() ? null : u;
    }
}
