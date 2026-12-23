package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.model.WaMessage;
import com.arcadedb.database.Database;
import com.arcadedb.database.Document;

import module java.base;

import static datapotter.arcadedbhelper.Query.query;

/**
 * Which addresses are one person. WhatsApp names a person by phone number (x@s.whatsapp.net) and by a hidden id (y@lid), and messages
 * are stored under whichever they came on. Nothing stored is changed: whoever reads or acts on a chat asks here for its addresses.
 *
 * <p>Two addresses are joined only on an exact pair somebody stated: the number stored with a hidden-id chat, or sent with a message.
 * A hidden id has the number of its newest message; a number that two hidden ids ever had (it was given to someone else) is joined
 * with neither, so two people never share a chat. One instance per linked number, in memory, kept current by {@link ChatTallies}.
 */
public final class Pairs {

    private static final String PHONE = "@s.whatsapp.net", HIDDEN = "@lid", SEVERAL = "";

    private record Number(String pn, long ts) {}

    private final Map<String, Number> numbers = new HashMap<>();
    /** number → the one hidden id that ever had it, or {@link #SEVERAL}. */
    private final Map<String, String> hidden = new HashMap<>();
    /** The addresses that hold a chat record or a message. */
    private final Set<String> held = new HashSet<>();

    /** The addresses that hold this chat, the one that stands for it (the hidden id, where live messages come) first; the address itself when nothing is stored. */
    public static List<String> chat(Database db, String account, String jid) {
        return ChatTallies.of(db).pairs(db, account).chat(jid);
    }

    /** This address and the person's other one when it is known, stored or not. */
    public static List<String> both(Database db, String account, String jid) {
        var other = ChatTallies.of(db).pairs(db, account).other(jid);
        return other == null ? List.of(jid) : List.of(jid, other);
    }

    /** The phone-number address of a person's address, or null when it is not known (or this is a group). */
    public static String number(Database db, String account, String jid) {
        return ChatTallies.of(db).pairs(db, account).number(jid);
    }

    /** The address one message of this chat is stored under, which is the one WhatsApp knows it by. */
    public static String home(Database db, String account, String chat, String msgId) {
        var all = chat(db, account, chat);
        if (all.size() == 1 && all.getFirst().equals(chat)) return chat;
        return Stream.concat(Stream.of(chat), all.stream()).distinct()
                .filter(j -> query(db, WaMessage.TYPEDEF).eq(WaMessage.$key, WaMessage.keyOf(account, j, msgId)).firstOrNull() != null)
                .findFirst().orElse(chat);
    }

    synchronized List<String> chat(String jid) {
        var other = other(jid);
        if (other == null || !held.contains(other)) return List.of(jid);
        if (!held.contains(jid)) return List.of(other);
        return jid.endsWith(HIDDEN) ? List.of(jid, other) : List.of(other, jid);
    }

    synchronized String other(String jid) {
        var me = person(jid);
        if (me == null) return null;
        if (me.endsWith(HIDDEN)) {
            var n = numbers.get(me);
            return n != null && me.equals(hidden.get(n.pn())) ? n.pn() : null;
        }
        var lid = hidden.get(me);
        if (lid == null || lid.equals(SEVERAL)) return null;
        return me.equals(numbers.get(lid).pn()) ? lid : null;
    }

    synchronized String number(String jid) {
        var me = person(jid);
        if (me == null || me.endsWith(PHONE)) return me;
        var n = numbers.get(me);
        return n == null ? null : n.pn();
    }

    /** A chat record: its number is the oldest word on the matter, since it is written once. */
    synchronized void record(Document d) {
        var jid = d.getString("jid");
        if (jid == null) return;
        held.add(jid);
        if (jid.endsWith(HIDDEN)) claim(jid, d.getString("pn"), 0);
    }

    /** A message: the numbers of its chat and of its sender. */
    synchronized void message(Document d, String chat, long ts) {
        held.add(chat);
        var sender = d.getString("sender");
        if (chat.endsWith(HIDDEN)) {
            var pn = d.getString("chatPn");
            // a call names its caller's number: the chat's own only when the caller is the chat's person
            if (pn != null && (!"call".equals(d.getString("type")) || chat.equals(person(sender)))) claim(chat, pn, ts);
        }
        if (sender != null && sender.endsWith(HIDDEN) && !sender.equals(chat)) claim(sender, d.getString("senderPn"), ts);
    }

    synchronized void claim(String lid, String number, long ts) {
        if (number == null) return;
        var had = numbers.get(lid);
        if (had != null && had.pn().equals(number) && had.ts() >= ts) return;
        var who = person(lid);
        var pn = person(number);
        if (who == null || pn == null || !who.endsWith(HIDDEN) || !pn.endsWith(PHONE)) return;
        had = numbers.get(who);
        if (had == null || ts >= had.ts()) numbers.put(who, new Number(had != null && had.pn().equals(pn) ? had.pn() : pn, ts));
        hidden.merge(pn, who, (a, b) -> a.equals(b) ? a : SEVERAL);
    }

    /** A person's address without the device ("123:4@lid" is "123@lid"); null for a group, a channel, the status feed or no address. */
    static String person(String jid) {
        if (jid == null) return null;
        var at = jid.indexOf('@');
        if (at <= 0 || !(jid.endsWith(HIDDEN) || jid.endsWith(PHONE)) || at != jid.lastIndexOf('@')) return null;
        var colon = jid.indexOf(':');
        var end = colon < 0 ? at : colon;
        if (end == 0) return null;
        for (var i = 0; i < end; i++) if (jid.charAt(i) < '0' || jid.charAt(i) > '9') return null;
        return colon < 0 ? jid : jid.substring(0, colon) + jid.substring(at);
    }
}
