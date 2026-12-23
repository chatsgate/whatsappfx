package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.google.GoogleContacts;
import chatsgate.whatsappfx.core.google.NameRules;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;

import module java.base;

/**
 * What a person is called, from everything known under both their addresses. A name somebody saved comes before the one a person gave
 * themselves ("~name"), and a hidden id is never shown as if it were a number.
 */
public final class Called {

    public static final String UNKNOWN = "Unknown number";

    private Called() {}

    /**
     * The name of one chat, or null. {@code contacts}: the contact list's name for an address, "~name" when it is only their own;
     * {@code stored}: the names of its chat records. Older versions stored a person's own name without the "~": it is known by being
     * the one the contact list has.
     */
    static String name(boolean group, List<String> addresses, Function<String, String> contacts, List<String> stored) {
        String own = null;
        if (!group) for (var a : addresses) {
            var n = a == null ? null : contacts.apply(a);
            if (n == null) continue;
            if (!NameRules.isPush(n)) return n;
            if (own == null) own = n;
        }
        for (var s : stored) {
            if (s == null || s.isBlank()) continue;
            if (group || !NameRules.isPush(s) && !NameRules.display(null, null, null, s, null).equals(own)) return s;
            if (own == null) own = s;
        }
        return own;
    }

    /**
     * Who sent a message or calls, for a notice: the saved name, else their own ("~name") from the contacts, else the chat's name,
     * else "+number", else the name on the message, else {@link #UNKNOWN}.
     */
    static String sender(Database db, String account, JsonObject data) {
        var from = Pairs.person(Json.str(data, "sender"));
        var pn = Pairs.person(Json.str(data, "senderPn"));
        if (pn == null && from != null) pn = Pairs.number(db, account, from);
        var cache = ChatTallies.of(db);
        var name = name(false, Arrays.asList(pn, from), a -> cache.name(db, account, a), List.of());
        if (name != null) return name;
        var chat = Json.str(data, "chat");
        var of = chat == null ? null : JoinedChats.one(db, account, chat).get("name");
        if (of != null) return of.toString();
        if (pn != null) return "+" + ChatInfo.user(pn);
        var push = Json.str(data, "pushName");
        return push == null || push.isBlank() ? UNKNOWN : NameRules.display(null, null, null, push, null);
    }

    /** For a call: the saved name (address book, then WhatsApp's), else "+number", else "~their own name", else {@link #UNKNOWN}. */
    public static String forCall(Database db, String account, String chat) {
        if (chat == null) return UNKNOWN;
        var row = JoinedChats.one(db, account, chat);
        var name = row.get("name") == null ? null : row.get("name").toString();
        if (Pairs.person(chat) == null) return name != null && !name.isBlank() ? name : chat.split("[:@]")[0];
        var pn = Pairs.number(db, account, chat);
        var book = pn == null ? null : GoogleContacts.shared().nameFor(pn);
        if (book != null) return book;
        if (name != null && !NameRules.isPush(name)) return name;
        return pn != null ? "+" + ChatInfo.user(pn) : name != null ? name : UNKNOWN;
    }
}
