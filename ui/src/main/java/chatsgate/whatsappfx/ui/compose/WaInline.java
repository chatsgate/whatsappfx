package chatsgate.whatsappfx.ui.compose;

import com.atlassian.prosemirror.model.Node;

import module java.base;

/**
 * One block's text with its marks as WhatsApp writes them. Spaces at the edge of a marked run go outside the markers ("*bold* text",
 * never "*bold *text", which WhatsApp would show with its asterisks), a line break ends every run, and a pair that WhatsApp would not
 * take as formatting (inside a word, around nothing) is left out, so no stray marker is ever sent.
 */
final class WaInline {

    static final List<String> ORDER = List.of("strong", "em", "strike");
    static final Map<String, String> DELIM = Map.of("strong", "*", "em", "_", "strike", "~");
    static final Pattern IMAGE = Pattern.compile("(?s)!\\[(.*)]\\((\\S*)(?:\\s+\"[^\"]*\")?\\)"), TAG = Pattern.compile("(?s)<[^>]*>"),
            BR = Pattern.compile("(?is)<br\\s*/?>"), LEAD = Pattern.compile("^\\s+"), TRAIL = Pattern.compile("\\s+$");

    /** A piece of the output: text, or the opening or closing marker of a mark. */
    private record Tok(String text, String mark, boolean open) {
        String out() { return mark == null ? text : DELIM.get(mark); }
    }

    private WaInline() {}

    /** In a heading the whole line is bold already, so bold inside it is not marked again. */
    static String of(List<Node> inline, boolean heading) {
        var toks = new ArrayList<Tok>();
        var open = new ArrayList<String>();
        String href = null;
        var linkText = new StringBuilder();
        for (var n : inline) {
            var h = n.isText() ? href(n) : null;
            if (!Objects.equals(h, href)) { link(toks, href, linkText.toString()); href = h; linkText.setLength(0); }
            if (!n.isText()) { close(toks, open, 0); toks.add(text("hard_break".equals(n.getType().getName()) ? "\n" : n.getTextContent())); continue; }
            var marks = n.getMarks().stream().map(m -> m.getType().getName()).filter(m -> !(heading && m.equals("strong"))).toList();
            var t = marks.contains("raw") ? raw(n.getText()) : n.getText();
            linkText.append(t);
            if (marks.contains("code")) { close(toks, open, 0); toks.add(text("```" + t + "```")); continue; }
            var want = ORDER.stream().filter(marks::contains).toList();
            var keep = 0;
            while (keep < open.size() && want.contains(open.get(keep))) keep++;
            close(toks, open, keep);
            var add = want.stream().filter(m -> !open.contains(m)).toList();
            var lead = LEAD.matcher(t);
            if (!add.isEmpty() && lead.find()) { toks.add(text(lead.group())); t = t.substring(lead.end()); }
            for (var m : add) { toks.add(new Tok(null, m, true)); open.add(m); }
            toks.add(text(t));
        }
        close(toks, open, 0);
        link(toks, href, linkText.toString());
        return render(toks);
    }

    static Tok text(String s) { return new Tok(s, null, false); }

    /** Closes the open marks above {@code keep}, innermost first; trailing spaces of the text before go after the markers. */
    static void close(List<Tok> toks, List<String> open, int keep) {
        if (open.size() <= keep) return;
        var trail = "";
        if (!toks.isEmpty() && toks.getLast().mark() == null) {
            var m = TRAIL.matcher(toks.getLast().text());
            if (m.find()) { trail = m.group(); toks.set(toks.size() - 1, text(toks.getLast().text().substring(0, m.start()))); }
        }
        while (open.size() > keep) toks.add(new Tok(null, open.removeLast(), false));
        if (!trail.isEmpty()) toks.add(text(trail));
    }

    /** After a link's text, its address in brackets, unless the text already is the address. */
    static void link(List<Tok> toks, String href, String shown) {
        if (href == null || href.isBlank() || bare(href).equals(bare(shown))) return;
        toks.add(text(" (" + href + ")"));
    }

    static String bare(String s) {
        return s.strip().replaceFirst("(?i)^(mailto:|tel:|https?://)", "").replaceFirst("^www\\.", "").replaceFirst("/$", "").toLowerCase(Locale.ROOT);
    }

    static String href(Node n) {
        for (var m : n.getMarks()) if ("link".equals(m.getType().getName()) && m.getAttrs().get("href") instanceof String h) return h;
        return null;
    }

    /** What the reader kept as it was (a picture, inline HTML): a picture as its words and address, a line break tag as a line break, other tags left out. */
    static String raw(String t) {
        var img = IMAGE.matcher(t.strip());
        if (img.matches()) return img.group(1).isBlank() ? img.group(2) : img.group(1) + " (" + img.group(2) + ")";
        return TAG.matcher(BR.matcher(t).replaceAll("\n")).replaceAll("");
    }

    /** The text, with every marker pair WhatsApp would not read as formatting left out. */
    static String render(List<Tok> toks) {
        for (var round = 0; round < 8; round++) {
            var start = new int[toks.size() + 1];
            var sb = new StringBuilder();
            for (var i = 0; i < toks.size(); i++) { start[i] = sb.length(); sb.append(toks.get(i).out()); }
            start[toks.size()] = sb.length();
            var drop = new TreeSet<Integer>();
            var stack = new ArrayDeque<Integer>();
            for (var i = 0; i < toks.size(); i++) {
                var t = toks.get(i);
                if (t.mark() == null) continue;
                if (t.open()) { stack.push(i); continue; }
                var o = stack.pop();
                var inside = sb.substring(start[o + 1], start[i]);
                if (inside.isBlank() || Character.isWhitespace(inside.codePointAt(0)) || Character.isWhitespace(inside.codePointBefore(inside.length()))
                        || word(sb, start[o] - 1, true) || word(sb, start[i + 1], false)) { drop.add(o); drop.add(i); }
            }
            if (drop.isEmpty()) return sb.toString();
            for (var i : drop.descendingSet()) toks.remove((int) i);
        }
        return toks.stream().map(Tok::out).collect(java.util.stream.Collectors.joining());
    }

    /** A letter or digit right outside a marker: WhatsApp would show the marker. */
    static boolean word(CharSequence s, int at, boolean before) {
        if (at < 0 || at >= s.length()) return false;
        var cp = before ? Character.codePointBefore(s, at + 1) : Character.codePointAt(s, at);
        return Character.isLetterOrDigit(cp);
    }
}
