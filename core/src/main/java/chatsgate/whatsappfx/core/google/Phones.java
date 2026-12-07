package chatsgate.whatsappfx.core.google;

/**
 * Phone numbers as the digits of their international form, the one shape both sides can be compared in: WhatsApp's user part of a
 * jid ("15551230001") and an address-book entry ("+1 (555) 123-0001"). No plus sign is kept; a number is a string of digits.
 */
public final class Phones {

    private Phones() { }

    /**
     * The international digits of a number as typed in an address book, or null when it cannot be one.
     *
     * @param raw            "+1 555 123 0001", "001 555 123 0001", "(0)20 7946 0001", "0771 234 5678", ...
     * @param defaultCountry the country calling code without plus ("44") used for a number written the national way (a leading
     *                       trunk 0); blank means such numbers cannot be placed and are dropped
     */
    public static String e164(String raw, String defaultCountry) {
        if (raw == null) return null;
        var s = raw.strip();
        var international = s.startsWith("+");
        // "(0)" is a trunk prefix written inside an international number
        s = s.replaceAll("\\(0\\)", "");
        var d = digitsOf(s);
        if (d.isEmpty()) return null;
        if (!international && d.startsWith("00")) {
            d = d.substring(2);
            international = true;
        }
        if (!international) {
            var cc = defaultCountry == null ? "" : digitsOf(defaultCountry);
            if (d.startsWith("0")) {
                if (cc.isEmpty()) return null;
                d = cc + d.replaceFirst("^0+", "");
            } else if (!cc.isEmpty() && d.length() <= 10 && !d.startsWith(cc)) {
                // a national number written without its trunk zero (US style "555 123 0001")
                d = cc + d;
            }
        }
        return d.length() < 7 || d.length() > 15 ? null : d;
    }

    /** The digits of a WhatsApp jid ("15551230001:7@s.whatsapp.net" gives "15551230001"), or null. */
    public static String ofJid(String jid) {
        if (jid == null) return null;
        var at = jid.indexOf('@');
        var local = at < 0 ? jid : jid.substring(0, at);
        var colon = local.indexOf(':');
        var d = digitsOf(colon < 0 ? local : local.substring(0, colon));
        return d.isEmpty() ? null : d;
    }

    static String digitsOf(String s) {
        var b = new StringBuilder();
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            if (c >= '0' && c <= '9') b.append(c);
        }
        return b.toString();
    }
}
