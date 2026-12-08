package chatsgate.whatsappfx.ui.format;

import module java.base;

import static chatsgate.whatsappfx.ui.format.Run.*;

/**
 * One line's *bold*, _italic_, ~strike~, ```monospace``` and `code`, by WhatsApp's rules: an opening marker stands at the start or
 * after a character that is not a letter or digit, and has no space after it; a closing marker has no space before it and no letter or
 * digit after it. So snake_case_name and 2*3*4 stay as typed, and 👍*done* is bold. Different markers nest (*_x_*). Links, @mentions
 * phone numbers and the two kinds of code are taken out first, whole: a marker inside them is text.
 */
final class Inline {

    static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s<>\"]+");
    static final char OPEN = '', CLOSE = '';
    static final String PUNCT = ".,;:!?)]}'\"", MARKS = "*_~`";

    /** A piece taken out whole: [end, flag], keyed by where it starts. */
    record Atom(int start, int end, int flag, String text) {}

    private Inline() {}

    static List<Run> of(String s) {
        var atoms = atoms(s);
        var out = new ArrayList<Run>();
        spans(s, 0, s.length(), 0, atoms, out);
        return merge(out);
    }

    static TreeMap<Integer, Atom> atoms(String s) {
        var at = new TreeMap<Integer, Atom>();
        for (int i = s.indexOf(OPEN); i >= 0; i = s.indexOf(OPEN, i + 1)) {
            var j = s.indexOf(CLOSE, i);
            if (j < 0) break;
            add(at, new Atom(i, j + 1, MENTION, s.substring(i + 1, j)));
            i = j;
        }
        for (var i = 0; (i = s.indexOf("```", i)) >= 0; ) {
            var j = s.indexOf("```", i + 3);
            if (j < 0) break;
            if (j > i + 3 && !s.substring(i + 3, j).isBlank() && add(at, new Atom(i, j + 3, MONO, s.substring(i + 3, j)))) i = j + 3;
            else i += 3;
        }
        var m = URL.matcher(s);
        while (m.find()) {
            var url = trim(m.group(), s.substring(Math.max(0, m.start() - 3), m.start()));
            if (!url.isEmpty()) add(at, new Atom(m.start(), m.start() + url.length(), LINK, url));
        }
        for (var i = 0; (i = s.indexOf('`', i)) >= 0; i++) {
            if (at.floorEntry(i) != null && at.floorEntry(i).getValue().end() > i || !opens(s, i) || s.startsWith("``", i) || i > 0 && s.charAt(i - 1) == '`') continue;
            var j = s.indexOf('`', i + 1);
            if (j < 0) break;
            var inner = s.substring(i + 1, j);
            if (!inner.isBlank() && inner.indexOf('\n') < 0 && closes(s, j) && add(at, new Atom(i, j + 1, CODE, inner))) i = j;
        }
        for (var p : PhoneNumbers.in(s)) add(at, new Atom(p.start(), p.end(), PHONE, p.text()));
        return at;
    }

    /** A sentence's full stop or bracket is not part of a link, nor a marker closing what opened just before it (*https://x.org*). */
    static String trim(String url, String before) {
        var u = url;
        var open = new StringBuilder();
        for (var i = before.length() - 1; i >= 0 && MARKS.indexOf(before.charAt(i)) >= 0; i--) open.append(before.charAt(i));
        while (!u.isEmpty()) {
            var c = u.charAt(u.length() - 1);
            var marker = open.indexOf(String.valueOf(c));
            if (PUNCT.indexOf(c) < 0 && marker < 0) break;
            if (marker >= 0) open.deleteCharAt(marker);
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    /** Only where nothing taken out already overlaps. */
    static boolean add(TreeMap<Integer, Atom> at, Atom a) {
        var before = at.floorEntry(a.end() - 1);
        if (before != null && before.getValue().end() > a.start()) return false;
        at.put(a.start(), a);
        return true;
    }

    static void spans(String s, int from, int to, int flags, TreeMap<Integer, Atom> atoms, List<Run> out) {
        var buf = new StringBuilder();
        var i = from;
        while (i < to) {
            var atom = atoms.get(i);
            if (atom != null && atom.end() <= to) {
                flush(buf, flags, out);
                out.add(new Run(atom.text(), flags | atom.flag(), atom.flag() == LINK || atom.flag() == PHONE ? atom.text() : null));
                i = atom.end();
                continue;
            }
            var c = s.charAt(i);
            var f = flag(c);
            if (f != 0 && (flags & f) == 0 && opens(s, i)) {
                var j = close(s, i + 1, to, c, atoms);
                if (j > 0) {
                    flush(buf, flags, out);
                    spans(s, i + 1, j, flags | f, atoms, out);
                    i = j + 1;
                    continue;
                }
            }
            buf.append(c);
            i++;
        }
        flush(buf, flags, out);
    }

    static int flag(char c) {
        return switch (c) { case '*' -> BOLD; case '_' -> ITALIC; case '~' -> STRIKE; default -> 0; };
    }

    /** The closing marker of {@code c} after {@code from}, before {@code to}, never inside a link, mention or code; -1 if none. */
    static int close(String s, int from, int to, char c, TreeMap<Integer, Atom> atoms) {
        for (var k = from; k < to; k++) {
            var atom = atoms.get(k);
            if (atom != null) { k = atom.end() - 1; continue; }
            if (s.charAt(k) == '\n') return -1;
            if (s.charAt(k) == c && k > from && closes(s, k)) return k;
        }
        return -1;
    }

    static boolean opens(String s, int i) {
        if (i + 1 >= s.length()) return false;
        var next = s.charAt(i + 1);
        if (Character.isWhitespace(next) || next == s.charAt(i)) return false;
        return i == 0 || !word(s.codePointBefore(i));
    }

    static boolean closes(String s, int k) {
        if (k == 0 || Character.isWhitespace(s.charAt(k - 1))) return false;
        return k + 1 >= s.length() || !word(s.codePointAt(k + 1));
    }

    /** A letter or digit, or a mark that belongs to one (the vowel signs of Indic scripts). */
    static boolean word(int cp) {
        if (Character.isLetterOrDigit(cp)) return true;
        var t = Character.getType(cp);
        return t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK || t == Character.ENCLOSING_MARK;
    }

    static void flush(StringBuilder buf, int flags, List<Run> out) {
        if (buf.isEmpty()) return;
        out.add(Run.of(buf.toString(), flags));
        buf.setLength(0);
    }

    /** Neighbours with the same look become one run. */
    static List<Run> merge(List<Run> runs) {
        var out = new ArrayList<Run>();
        for (var r : runs) {
            if (!out.isEmpty() && out.getLast().flags() == r.flags() && r.href() == null && out.getLast().href() == null && !r.is(MENTION | CODE))
                out.set(out.size() - 1, Run.of(out.getLast().text() + r.text(), r.flags()));
            else out.add(r);
        }
        return out;
    }
}
