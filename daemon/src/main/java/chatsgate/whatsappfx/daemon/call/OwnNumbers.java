package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.daemon.Accounts;

import module java.base;

/**
 * Whether the other side of a call is one of the numbers linked in this app, by phone number or by LID. Only such calls may use the
 * WAV test ports and the test recordings folder: a call with anyone else always gets the real devices, whatever the settings or the
 * environment say. Asked at the moment a device opens, from the numbers' live status, so a number not yet linked counts as no one.
 */
public final class OwnNumbers implements Predicate<String> {

    static final String PHONE = "s.whatsapp.net", LID = "lid";

    final Supplier<? extends Collection<String>> ids;

    public OwnNumbers(Supplier<? extends Collection<String>> ids) {
        this.ids = ids;
    }

    public static OwnNumbers of(Accounts accounts) {
        return new OwnNumbers(() -> accounts.all().stream().flatMap(h -> h.ownIds().stream()).toList());
    }

    @Override
    public boolean test(String peer) {
        var k = key(peer);
        return k != null && ids.get().stream().map(OwnNumbers::key).anyMatch(k::equals);
    }

    /** {@code user@server} without the device, for a person's phone-number or LID address; null for anything else (a group, a broadcast, garbage). */
    static String key(String jid) {
        if (jid == null) return null;
        var at = jid.lastIndexOf('@');
        if (at <= 0) return null;
        var server = jid.substring(at + 1).strip().toLowerCase(Locale.ROOT);
        var user = jid.substring(0, at).split(":", 2)[0].strip();
        if (!(server.equals(PHONE) || server.equals(LID)) || !user.matches("[0-9]{5,}")) return null;
        return user + "@" + server;
    }
}
