package chatsgate.whatsappfx.ui.compose;

import com.atlassian.prosemirror.model.Node;
import prosefx.markdown.Lossless;

import module java.base;

/**
 * The reply box's Markdown as WhatsApp text, the only thing that is ever sent: **bold** as *bold*, _italic_ as _italic_, ~~strike~~ as
 * ~strike~, `code` and fenced blocks as ```monospace```, a heading as a bold line, lists as "- " and "1. " lines, a link as its text
 * with the address after it, and the blank lines between blocks as they were typed. The text is read with prosefx's own reader, so
 * what counts as formatting is exactly what the editor shows; WhatsApp has no escapes, so a literal * or _ goes out as typed.
 */
public final class WaText {

    static final Pattern FENCE = Pattern.compile("^\\s*(`{3,}|~{3,})");

    private WaText() {}

    public static String of(String markdown) { return of(markdown, Set.of()); }

    /** {@code tight}: the top-level blocks that follow the one before them with no blank line (a line typed after leaving a list, see {@link WaKeys#tight}). */
    public static String of(String markdown, Set<Integer> tight) {
        if (markdown == null || markdown.isBlank()) return "";
        var out = new StringBuilder();
        blocks(kids(Lossless.read(markdown)), "", out, tight);
        return out.toString().strip();
    }

    static void blocks(List<Node> nodes, String indent, StringBuilder out) { blocks(nodes, indent, out, Set.of()); }

    static void blocks(List<Node> nodes, String indent, StringBuilder out, Set<Integer> tight) {
        for (var i = 0; i < nodes.size(); i++) {
            var n = nodes.get(i);
            if (i > 0) out.append('\n').append("\n".repeat(tight.contains(i) ? 0 : blankLines(n)));
            out.append(indent).append(block(n, indent));
        }
    }

    /** One block: its first line as it starts, every further line after {@code indent}. */
    static String block(Node n, String indent) {
        return switch (n.getType().getName()) {
            case "paragraph" -> (Boolean.TRUE.equals(n.getAttrs().get("verbatim")) ? verbatim(n) : WaInline.of(kids(n), false)).replace("\n", "\n" + indent);
            case "heading" -> { var t = WaInline.of(kids(n), true).strip(); yield t.isEmpty() ? "" : "*" + t + "*"; }
            case "bullet_list", "ordered_list" -> list(n, indent);
            default -> n.getTextContent().replace("\n", "\n" + indent);
        };
    }

    static String list(Node list, String indent) {
        var ordered = "ordered_list".equals(list.getType().getName());
        var number = list.getAttrs().get("order") instanceof Number o ? o.intValue() : 1;
        var out = new StringBuilder();
        var first = true;
        for (var item : kids(list)) {
            var marker = ordered ? number++ + ". " : bullet(item);
            if (!first) out.append('\n').append("\n".repeat(blankLines(item))).append(indent);
            first = false;
            var body = kids(item);
            var inner = indent + " ".repeat(marker.length());
            var head = body.isEmpty() ? "" : block(body.getFirst(), inner);
            out.append(head.isEmpty() ? marker.strip() : marker + head);
            if (body.isEmpty()) continue;
            for (var b : body.subList(1, body.size())) out.append('\n').append("\n".repeat(blankLines(b))).append(inner).append(block(b, inner));
        }
        return out.toString();
    }

    /** "- " for a bullet, or "* " when that is how it was typed: WhatsApp takes both; "+ " is not one of its own. */
    static String bullet(Node item) {
        return item.getAttrs().get("marker") instanceof String m && m.startsWith("*") ? "* " : "- ";
    }

    /** A fenced block as monospace (its fence lines dropped); front matter, the other verbatim block, as it was. */
    static String verbatim(Node n) {
        var sb = new StringBuilder();
        for (var c : kids(n)) sb.append(c.isText() ? c.getText() : "\n");
        var lines = new ArrayList<>(List.of(sb.toString().split("\n", -1)));
        var open = FENCE.matcher(lines.getFirst());
        if (!open.find()) return sb.toString();
        lines.removeFirst();
        var close = Pattern.quote(open.group(1).substring(0, 1)) + "{" + open.group(1).length() + ",}";
        if (!lines.isEmpty() && lines.getLast().strip().matches(close)) lines.removeLast();
        var code = String.join("\n", lines);
        return code.isBlank() ? "" : "```" + code + "```";
    }

    /** The blank lines the person left above this block; a list counts its first item's. None recorded: one, the usual gap. */
    static int blankLines(Node n) {
        var gap = n.getAttrs().get("gap");
        if (gap == null && !n.isTextblock() && n.getChildCount() > 0) return blankLines(kids(n).getFirst());
        return gap instanceof String g ? (int) g.chars().filter(c -> c == '\n').count() : 1;
    }

    static List<Node> kids(Node n) {
        return n.getContent().getContent();
    }
}
