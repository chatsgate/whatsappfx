package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.format.Run;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.text.Text;

import module java.base;

import static chatsgate.whatsappfx.ui.format.Run.*;

/** The nodes of one line's runs: bold, italic, struck through, monospace, `code` on a tint, links and phone numbers to click, @mentions in colour. */
final class Runs {

    static final String MONO_FONT = "-fx-font-family: 'Consolas', 'Cascadia Mono', 'Courier New', monospace;";

    private Runs() {}

    static List<Node> nodes(List<Run> runs, String base, boolean clickable) {
        var out = new ArrayList<Node>();
        for (var r : runs) {
            var style = base + style(r);
            if (r.is(CODE)) out.add(code(r.text(), style));
            else if (r.is(LINK) && clickable) out.add(RichText.link(r.text(), style));
            else if (r.is(LINK)) out.addAll(Emoji.texts(r.text(), style + RichText.ACCENT));
            else if (r.is(PHONE) && clickable) out.add(PhoneMenu.link(r.text(), style));
            else if (r.is(MENTION)) out.addAll(Emoji.texts(r.text(), style + RichText.ACCENT + " -fx-font-weight: bold;"));
            else out.addAll(Emoji.texts(r.text(), style));
        }
        return out;
    }

    static String style(Run r) {
        var sb = new StringBuilder();
        if (r.is(BOLD)) sb.append(" -fx-font-weight: bold;");
        if (r.is(ITALIC)) sb.append(" -fx-font-style: italic;");
        if (r.is(STRIKE)) sb.append(" -fx-strikethrough: true;");
        if (r.is(MONO | CODE)) sb.append(' ').append(MONO_FONT);
        return sb.toString();
    }

    /** Inline code: monospace on a small tint, as WhatsApp draws it; one piece, so it does not break inside. */
    static Label code(String text, String style) {
        var l = new Label(text);
        l.getStyleClass().add("wa-code");
        l.setStyle(style.replace("-fx-fill:", "-fx-text-fill:"));
        l.setMinWidth(0);
        return l;
    }

    static Text text(String s, String base) {
        var t = new Text(s);
        t.setStyle(base);
        return t;
    }

    static List<Node> texts(String s, String base) { return Emoji.texts(s, base); }
}
