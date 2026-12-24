package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.core.google.GoogleContacts;
import chatsgate.whatsappfx.core.google.NameRules;
import chatsgate.whatsappfx.core.google.Phones;
import chatsgate.whatsappfx.daemon.Hub;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Who a number is. In groups WhatsApp now addresses people by LID (a number that is not their phone), so an
 * "@mention" arrives as "@<digits>" and a sender as "<digits>@lid". The connector's resolve maps a LID to the phone
 * number and that to the name saved in this account's contacts; failing that, the name the person shows themselves
 * (the push name on their messages). Answers are kept for the life of the app, so each person is asked about once.
 */
final class People {

    /** Marks a mention in message text, so {@link RichText} can draw it as a mention and drop the marks. */
    static final char OPEN = '', CLOSE = '';
    static final Pattern MENTION = Pattern.compile("@(\\d{5,})");

    /** digits of a jid → a name; "" once asked and nothing was found. */
    private static final Map<String, String> names = new ConcurrentHashMap<>();
    /** digits of a LID → the phone number's digits: the address book knows numbers only. */
    private static final Map<String, String> phones = new ConcurrentHashMap<>();
    /** group jid → its subject; "" once asked and nothing was found. */
    private static final Map<String, String> groups = new ConcurrentHashMap<>();

    private People() {}

    static String digits(String jid) {
        return ChatData.digits(jid);
    }

    /** "+number", also for a hidden id whose number is known; else that it is not known. Never blocks. */
    static String number(String jid) {
        var d = digits(jid);
        var pn = jid.endsWith("@lid") ? phones.get(d) : d;
        return pn == null ? chatsgate.whatsappfx.daemon.Called.UNKNOWN : "+" + pn;
    }

    /** The known name for this jid, or null. Never blocks. */
    static String name(String jid) {
        if (jid == null) return null;
        return lookup(digits(jid));
    }

    /** Precedence like a phone: your Google address book, then WhatsApp's saved name, then the person's own "~name"; null when none. */
    private static String lookup(String d) {
        var g = GoogleContacts.shared().nameFor(phones.getOrDefault(d, d));
        if (g != null) return g;
        var n = names.get(d);
        return n == null || n.isEmpty() ? null : n;
    }

    /** The address-book name for a chat's number (digits or jid, whichever form is known), or null. */
    static String addressBook(String... jidsOrDigits) {
        for (var j : jidsOrDigits) {
            var d = Phones.ofJid(j);
            if (d == null) continue;
            var g = GoogleContacts.shared().nameFor(phones.getOrDefault(d, d));
            if (g != null) return g;
        }
        return null;
    }

    /** Saved or renamed here: known at once, under every address of the person. */
    static void saved(String name, String... jids) {
        for (var j : jids) if (j != null) names.put(digits(j), name);
    }

    /** A group's subject if it has been asked for; null before that. */
    static String group(String jid) {
        var n = groups.get(jid);
        return n == null || n.isEmpty() ? null : n;
    }

    /** Asks WhatsApp for the subjects of groups whose name is not stored. One connector call; io thread only. */
    static void learnGroups(Hub hub, Collection<String> jids) {
        var ask = jids.stream().filter(j -> j != null && j.endsWith("@g.us") && !groups.containsKey(j)).toList();
        if (ask.isEmpty() || hub.archive()) return;
        try {
            var reply = hub.connector.call("resolve", Map.of("jids", ask), 60);
            if (reply.get("ok").getAsBoolean())
                for (var e : reply.getAsJsonArray("result")) {
                    var row = e.getAsJsonObject();
                    var jid = str(row, "jid");
                    var name = str(row, "name");
                    if (jid != null && name != null && !name.isBlank()) groups.put(jid, name);
                }
        } catch (Exception ex) {
            Log.warn("group names not resolved: " + ex.getMessage());
        }
        for (var j : ask) groups.putIfAbsent(j, "");
    }

    /**
     * Asks about the people not yet known: the senders given, and everyone mentioned in {@code texts} (as LID and as
     * phone number, since the digits alone do not say which). One connector call; blocks, so io thread only.
     * {@code pushNames} (jid → the name on their messages) is the fallback.
     */
    static void learn(Hub hub, Collection<String> senders, Collection<String> texts, Map<String, String> pushNames) {
        var ask = new LinkedHashSet<String>();
        for (var s : senders) if (s != null && !names.containsKey(digits(s)) && !phones.containsKey(digits(s))) ask.add(s);
        for (var t : texts) {
            if (t == null || t.indexOf('@') < 0) continue;
            var m = MENTION.matcher(t);
            while (m.find()) {
                var d = m.group(1);
                if (names.containsKey(d)) continue;
                ask.add(d + "@lid");
                ask.add(d + "@s.whatsapp.net");
            }
        }
        if (ask.isEmpty()) return;
        if (!hub.archive()) try {
            var reply = hub.connector.call("resolve", Map.of("jids", ask.stream().toList()), 30);
            if (reply.get("ok").getAsBoolean()) {
                for (var e : reply.getAsJsonArray("result")) {
                    var row = e.getAsJsonObject();
                    var jid = str(row, "jid");
                    var pn = str(row, "pn");
                    if (jid != null && pn != null && !digits(pn).equals(digits(jid))) phones.put(digits(jid), digits(pn));
                    var push = str(row, "pushName");
                    var saved = str(row, "fullName");
                    var business = str(row, "businessName");
                    var name = str(row, "name");
                    // an older connector sends only "name", the best of the four: when it is not the push name it is a saved one
                    if (saved == null && business == null && name != null && !name.equals(push)) saved = name;
                    if (saved == null && business == null && push == null && name != null) push = name;
                    var shown = NameRules.display(null, saved, business, push, null);
                    if (jid != null && shown != null) names.put(digits(jid), shown);
                }
            }
        } catch (Exception ex) {
            Log.warn("names not resolved: " + ex.getMessage());
        }
        for (var jid : ask) {
            var d = digits(jid);
            if (names.containsKey(d)) continue;
            var push = pushNames.get(jid);
            if (push != null && !push.isBlank()) names.put(d, NameRules.display(null, null, null, push, null));
            else if (jid.endsWith("@s.whatsapp.net")) names.putIfAbsent(d, "");
        }
        // a mention that matched nothing under either form is settled as unknown, so it is not asked again
        for (var jid : ask) names.putIfAbsent(digits(jid), "");
    }

    /** "@<digits>" → "@Name" where the name is known, marked as a mention; unknown ones stay as they are. */
    static String mentions(String text) {
        if (text == null || text.indexOf('@') < 0) return text;
        var m = MENTION.matcher(text);
        var out = new StringBuilder();
        while (m.find()) {
            var n = lookup(m.group(1));
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(
                    n == null || n.isEmpty() ? m.group() : OPEN + "@" + n + CLOSE));
        }
        m.appendTail(out);
        return out.toString();
    }

    static String plain(String text) {
        return text == null ? null : text.replace(String.valueOf(OPEN), "").replace(String.valueOf(CLOSE), "");
    }

    private static String str(com.google.gson.JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }
}
