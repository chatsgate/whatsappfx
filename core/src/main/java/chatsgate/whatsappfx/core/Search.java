package chatsgate.whatsappfx.core;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a typed search finds: names without regard to case or accents, and phone numbers however they are written
 * ("+1 (555) 012-3456", "00 1 555 012 3456", a national "0555 012 3456", or just the last digits).
 */
public final class Search {

    /** Only the Latin, Greek and Cyrillic accents: the combining marks of other scripts are vowels and stay. */
    private static final Pattern ACCENTS = Pattern.compile("[\\u0300-\\u036f]+");
    private static final Pattern NUMBER = Pattern.compile("[+\\d\\s().\\-\\u00a0\\u2010-\\u2015\\u202a-\\u202e\\u2066-\\u2069]+");
    private static final int MIN_NATIONAL = 6;

    private final String text, digits, national;

    private Search(String needle) {
        var raw = needle == null ? "" : needle.strip();
        text = fold(raw);
        var d = NUMBER.matcher(raw).matches() ? digits(raw.replace("(0)", "")) : "";
        digits = d;
        var n = d.replaceFirst("^0+", "");
        national = n.length() < d.length() && n.length() >= MIN_NATIONAL ? n : "";
    }

    public static Search of(String needle) {
        return new Search(needle);
    }

    public boolean empty() {
        return text.isEmpty();
    }

    /** A name or id, already put through {@link #fold}. */
    public boolean text(String folded) {
        return folded != null && folded.contains(text);
    }

    /** A phone number as digits only. */
    public boolean number(String phone) {
        return phone != null && !digits.isEmpty() && (phone.contains(digits) || !national.isEmpty() && phone.contains(national));
    }

    public static String fold(String s) {
        if (s == null) return null;
        var plain = s.chars().allMatch(c -> c < 128) ? s : ACCENTS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        return plain.toLowerCase(Locale.ROOT);
    }

    private static String digits(String s) {
        var b = new StringBuilder();
        s.chars().filter(c -> c >= '0' && c <= '9').forEach(c -> b.append((char) c));
        return b.toString();
    }
}
