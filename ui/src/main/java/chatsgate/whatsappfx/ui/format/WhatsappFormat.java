package chatsgate.whatsappfx.ui.format;

import module java.base;

/**
 * WhatsApp's own formatting, read once for every place that shows a message: the bubbles draw the {@link Block}s, the chat list and
 * the quote strip use {@link #oneLine}, a notification {@link #plain}. Per WhatsApp's help page: *bold*, _italic_, ~strike~,
 * ```monospace``` (which may run over several lines), `inline code`, "- " or "* " before a bulleted item, "1. " before a numbered
 * one, "> " before a quote. A marker never reaches across a line break, except ```. Text with @mentions carries the marks of
 * {@code People} (U+E000, U+E001), which are taken out here.
 */
public final class WhatsappFormat {

    static final Pattern BULLET = Pattern.compile("^([ \\t]*)([-*])[ \\t]+(?=\\S)"), NUMBER = Pattern.compile("^([ \\t]*)(\\d{1,9})\\.[ \\t]+(?=\\S)"),
            QUOTE = Pattern.compile("^>[ \\t]"), SPACES = Pattern.compile("\\s+");

    private WhatsappFormat() {}

    public static List<Block> parse(String text) {
        var out = new ArrayList<Block>();
        if (text == null) return out;
        var indents = new ArrayDeque<Integer>();
        for (var line : lines(text.replace("\r\n", "\n"))) {
            var b = BULLET.matcher(line);
            var n = NUMBER.matcher(line);
            if (b.find() || n.find()) {
                var m = b.hasMatch() ? b : n;
                var indent = m.group(1).replace("\t", "    ").length();
                while (!indents.isEmpty() && indents.peek() > indent) indents.pop();
                if (indents.isEmpty() || indents.peek() < indent) indents.push(indent);
                var kind = m == b ? Kind.BULLET : Kind.NUMBER;
                out.add(new Block(kind, indents.size() - 1, kind == Kind.BULLET ? "•" : m.group(2) + ".", Inline.of(line.substring(m.end()))));
                continue;
            }
            indents.clear();
            var code = code(line);
            if (code != null) out.add(new Block(Kind.CODE, 0, null, List.of(Run.of(code, Run.MONO))));
            else if (QUOTE.matcher(line).find() && !line.substring(2).isBlank()) out.add(new Block(Kind.QUOTE, 0, null, Inline.of(line.substring(2))));
            else out.add(new Block(Kind.TEXT, 0, null, Inline.of(line)));
        }
        return out;
    }

    /** The lines of the text, a ``` block that runs over several lines kept as one. */
    static List<String> lines(String s) {
        var out = new ArrayList<String>();
        var start = 0;
        for (var at = 0; at < s.length(); at++) {
            if (s.startsWith("```", at)) {
                var close = s.indexOf("```", at + 3);
                if (close > at + 3 && !s.substring(at + 3, close).isBlank()) { at = close + 2; continue; }
            }
            if (s.charAt(at) == '\n') { out.add(s.substring(start, at)); start = at + 1; }
        }
        out.add(s.substring(start));
        return out;
    }

    /** A line that is one ``` block over several lines: what is inside it (a line break just inside the markers dropped); else null. */
    static String code(String line) {
        var t = line.strip();
        if (!t.startsWith("```") || !t.endsWith("```") || t.length() < 7 || t.indexOf('\n') < 0 || t.indexOf("```", 3) != t.length() - 3) return null;
        var inner = t.substring(3, t.length() - 3);
        if (inner.startsWith("\n")) inner = inner.substring(1);
        if (inner.endsWith("\n")) inner = inner.substring(0, inner.length() - 1);
        return inner;
    }

    /** A character that is part of a word for WhatsApp's markers: a letter, a digit, or a mark that belongs to one. */
    public static boolean wordChar(int cp) { return Inline.word(cp); }

    /** As a person reads it: markers gone, items as "• " or "3. " (nested ones indented), quotes without "> ". */
    public static String plain(String text) {
        var sb = new StringBuilder();
        for (var b : parse(text)) {
            if (!sb.isEmpty()) sb.append('\n');
            if (b.marker() != null) sb.append("  ".repeat(b.level())).append(b.marker()).append(' ');
            sb.append(b.text());
        }
        return sb.toString();
    }

    /** {@link #plain} on one line, for the chat list and the quote strip: every run of spaces, tabs and line breaks one space. */
    public static String oneLine(String text) {
        return text == null ? "" : SPACES.matcher(plain(text)).replaceAll(" ").strip();
    }
}
