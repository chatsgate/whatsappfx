package chatsgate.whatsappfx.ui.compose;

import module java.base;

/**
 * WhatsApp text (a draft from the command line, a message being edited) as Markdown for the reply box. First with its formatting
 * shown (*bold* drawn bold); that is used only when it converts back to exactly the same text. Otherwise every character is held
 * literally, so nothing typed is ever reinterpreted: Enter sends back what came in.
 */
public final class WaDraft {

    static final Pattern SPAN = Pattern.compile("```([^`\\n]+?)```|(?<![\\p{L}\\p{N}])([*_~])(?=[^\\s*_~])([^\\n]*?[^\\s])\\2(?![\\p{L}\\p{N}])");
    static final Pattern ORDERED = Pattern.compile("^(\\d{1,9})([.)])"), BULLET = Pattern.compile("^([-*])[ \\t]"), NUMBERED = Pattern.compile("^\\d{1,9}\\.[ \\t]");
    static final String SPECIAL = "\\*_~`[]<^&";

    private WaDraft() {}

    public static String markdown(String wa) {
        if (wa == null || wa.isBlank()) return "";
        var want = wa.strip();
        var rich = convert(wa, true);
        if (WaText.of(rich).equals(want)) return rich;
        return convert(wa, false);
    }

    static String convert(String wa, boolean rich) {
        var out = new StringBuilder();
        for (var line : wa.replace("\r\n", "\n").split("\n", -1)) {
            if (!out.isEmpty()) out.append('\n');
            var ws = line.length() - line.stripLeading().length();
            var text = line.substring(ws);
            out.append(line, 0, ws);
            var marker = rich ? marker(text) : "";
            out.append(marker).append(start(text.substring(marker.length()), !marker.isEmpty(), rich));
        }
        return out.toString();
    }

    /** A list marker WhatsApp also reads as one, kept as a Markdown list in the rich form. */
    static String marker(String text) {
        var b = BULLET.matcher(text);
        if (b.find()) return b.group();
        var n = NUMBERED.matcher(text);
        return n.find() ? n.group() : "";
    }

    /** The start of a line: what Markdown would take for a heading, quote, comment, list or fence is held as text. */
    static String start(String text, boolean afterMarker, boolean rich) {
        if (text.isEmpty()) return text;
        Function<String, String> rest = rich ? WaDraft::inline : WaDraft::escape;
        var o = ORDERED.matcher(text);
        if (!afterMarker && o.find()) return o.group(1) + "\\" + o.group(2) + rest.apply(text.substring(o.end()));
        var c = text.charAt(0);
        if (!afterMarker && "#>-+=".indexOf(c) >= 0) return "\\" + c + rest.apply(text.substring(1));
        return rest.apply(text);
    }

    /** WhatsApp's own *bold*, _italic_, ~strike~ and ```mono``` as Markdown; everything else literal. */
    static String inline(String s) {
        var out = new StringBuilder();
        var m = SPAN.matcher(s);
        var at = 0;
        while (m.find()) {
            out.append(escape(s.substring(at, m.start())));
            if (m.group(1) != null) out.append('`').append(m.group(1)).append('`');
            else {
                var d = switch (m.group(2)) { case "*" -> "**"; case "~" -> "~~"; default -> "_"; };
                out.append(d).append(inline(m.group(3))).append(d);
            }
            at = m.end();
        }
        return out.append(escape(s.substring(at))).toString();
    }

    static String escape(String s) {
        var out = new StringBuilder();
        for (var ch : s.toCharArray()) {
            if (SPECIAL.indexOf(ch) >= 0) out.append('\\');
            out.append(ch);
        }
        return out.toString();
    }
}
