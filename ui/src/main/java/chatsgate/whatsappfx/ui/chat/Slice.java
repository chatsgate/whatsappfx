package chatsgate.whatsappfx.ui.chat;

import module java.base;

/**
 * The words of a selected stretch of a message (PRP 0025), worked out apart from the screen so it can be tested. A line is a list of
 * pieces, as a TextFlow counts them: a run of text is as long as its text, any other node (inline code) one place and gives its own
 * text whole, and a piece that is only room (the time's corner, a direction mark) is counted but never copied.
 */
final class Slice {

    /** {@code text} is what a copy gets, {@code length} the places it takes in the flow, {@code room} true when it is never copied. */
    record Piece(String text, int length, boolean room) {
        static Piece words(String s) { return new Piece(s, s.length(), false); }
        static Piece unit(String s) { return new Piece(s, 1, false); }
        static Piece room(String s) { return new Piece("", s.length(), true); }
    }

    private Slice() {}

    /** The places of a line that are words: up to where the corner's room starts. */
    static int end(List<Piece> line) {
        var n = 0;
        var last = 0;
        for (var p : line) {
            n += p.length();
            if (!p.room()) last = n;
        }
        return last;
    }

    /** What lies in places {@code from} to {@code to} of one line. */
    static String of(List<Piece> line, int from, int to) {
        var sb = new StringBuilder();
        var at = 0;
        for (var p : line) {
            var a = at;
            var b = at + p.length();
            at = b;
            if (p.room() || b <= from || a >= to) continue;
            if (p.length() == 1 && p.text().length() != 1) sb.append(p.text()); // a unit comes whole or not at all
            else sb.append(p.text(), Math.max(from, a) - a, Math.min(to, b) - a);
        }
        return sb.toString();
    }

    /** The lines from {@code (line a, place pa)} to {@code (line b, place pb)}, one under the other as they stand. */
    static String of(List<List<Piece>> lines, int a, int pa, int b, int pb) {
        if (a > b || a == b && pa > pb) { var t = a; a = b; b = t; t = pa; pa = pb; pb = t; }
        var sb = new StringBuilder();
        for (var i = a; i <= b; i++) {
            var line = lines.get(i);
            var from = i == a ? pa : 0;
            var to = i == b ? pb : end(line);
            var part = of(line, from, Math.min(to, end(line)));
            // the line break of a flow is a "\n" piece of its own; lines of separate flows (items, quotes) need one added
            if (i > a && !sb.isEmpty() && sb.charAt(sb.length() - 1) != '\n') sb.append('\n');
            sb.append(part);
        }
        return sb.toString();
    }
}
