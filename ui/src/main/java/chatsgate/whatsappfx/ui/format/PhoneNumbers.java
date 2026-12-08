package chatsgate.whatsappfx.ui.format;

import module java.base;

/**
 * Phone numbers in a line of text: +CC or local, groups parted by single spaces or hyphens, one group maybe in brackets, 7 to 15
 * digits. Left alone: parts of words, ids and addresses, dates, times, decimals, amounts, and bare digit runs too short or too long
 * to be a number.
 */
public final class PhoneNumbers {

    static final String SEP = "[ \\u00a0\\u202f-]";
    static final Pattern RUN = Pattern.compile("(?:\\+ ?)?(?:\\([0-9]{1,5}\\)" + SEP + "?)?[0-9]++(?:(?:" + SEP + "|" + SEP + "?\\([0-9]{1,5}\\)" + SEP + "?)[0-9]++)*+");
    static final Pattern GROUP = Pattern.compile("[0-9]+"),
            DATE = Pattern.compile("(?:(?:19|20)\\d\\d[ -]\\d\\d?[ -]\\d\\d?|\\d\\d?[ -]\\d\\d?[ -](?:19|20)\\d\\d)(?:[ -].*)?|(?:19|20)\\d\\d ?- ?(?:19|20)\\d\\d"),
            AMOUNT = Pattern.compile("[1-9]\\d{0,2}(?: \\d{3})+");

    /** Where it stands in the line, and the number as written. */
    public record Found(int start, int end, String text) {}

    private PhoneNumbers() {}

    public static List<Found> in(String s) {
        var out = new ArrayList<Found>();
        if (s == null) return out;
        var m = RUN.matcher(s);
        while (m.find()) {
            if (!before(s, m.start()) || !after(s, m.end())) continue;
            var run = m.group();
            var plus = run.startsWith("+");
            var groups = GROUP.matcher(run).results().toList();
            // a whole number written without gaps stands alone: "9876543210 2 times", or two numbers side by side
            var whole = !plus && groups.stream().anyMatch(g -> g.group().length() >= 10)
                    && !(groups.size() == 2 && groups.getFirst().group().length() <= 3);
            if (whole) {
                for (var g : groups) if (g.group().length() >= 10 && g.group().length() <= 12) out.add(new Found(m.start() + g.start(), m.start() + g.end(), g.group()));
            } else if (number(run, plus, groups.size())) out.add(new Found(m.start(), m.end(), run));
        }
        return out;
    }

    static boolean number(String run, boolean plus, int groups) {
        var n = digits(run).length();
        if (n < 7 || n > 15) return false;
        if (plus) return true;
        if (groups == 1) return n >= 10 && n <= 12 || n == 9 && run.startsWith("0");
        return !DATE.matcher(run).matches() && !AMOUNT.matcher(run).matches();
    }

    static boolean before(String s, int i) {
        if (i == 0) return true;
        var c = s.codePointBefore(i);
        var prior = i > 1 ? s.codePointBefore(i - 1) : ' ';
        if (Inline.word(c) || "#/\\=.+@$€£₹%&?".indexOf(c) >= 0) return false;
        if (c == '_') return !Inline.word(prior);
        if (c == ':' || c == ',' || c == '-' || c == '*') return !Character.isDigit(prior);
        return true;
    }

    static boolean after(String s, int i) {
        if (i >= s.length()) return true;
        var c = s.codePointAt(i);
        var next = i + 1 < s.length() ? s.codePointAt(i + 1) : ' ';
        if (Inline.word(c) || "@%+=\\".indexOf(c) >= 0) return false;
        if (c == '_') return !Inline.word(next);
        if (".,:/-*".indexOf(c) >= 0) return !Character.isDigit(next);
        return true;
    }

    public static String digits(String number) {
        return number.replaceAll("[^0-9]", "");
    }

    /** The digits with the country code ("+…", "00…", or 11 digits and more not starting with 0), or null when it is a local number. */
    public static String international(String number) {
        var d = digits(number);
        if (number.startsWith("+")) return d;
        if (d.startsWith("00")) return d.length() > 8 ? d.substring(2) : null;
        return d.length() >= 11 && !d.startsWith("0") ? d : null;
    }

    /** Whether the written number means this known one (digits with country code): equal, or a local number that ends it. */
    public static boolean same(String written, String known) {
        if (known == null) return false;
        var k = digits(known);
        var full = international(written);
        if (full != null) return full.equals(k);
        var local = digits(written).replaceFirst("^0+", "");
        return digits(written).equals(k) || local.length() >= 8 && k.endsWith(local);
    }
}
