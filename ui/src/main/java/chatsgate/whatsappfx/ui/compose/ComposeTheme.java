package chatsgate.whatsappfx.ui.compose;

import javafx.scene.paint.Color;
import prosefx.view.Theme;

import module java.base;

/** The editor's colours from the window's own roles, so the text sits in the write pill as the plain box did: no page of its own. */
final class ComposeTheme {

    private ComposeTheme() {}

    static Theme of(Map<String, String> r, boolean dark) {
        var t = dark ? Theme.DARK : Theme.LIGHT;
        var acc = r.get("acc");
        String[][] tokens = {
                {"bg", "transparent"}, {"panel", r.get("pop")}, {"text", r.get("text")}, {"muted", r.get("muted")}, {"interim", r.get("muted")},
                {"code", r.get("text")}, {"link", r.get("link")}, {"line", r.get("line")}, {"border", r.get("line")}, {"active-line", "transparent"},
                {"hover", r.get("hover")}, {"handle", r.get("muted")}, {"select", r.get("sel")}, {"select-focus", acc},
                {"caret", dark ? acc : r.get("accInk")}, {"selection", rgba(acc, dark ? 0.35 : 0.28)}, {"number", r.get("muted")},
                {"code-bg", r.get("quoteIn")}, {"code-border", r.get("line")}};
        for (var k : tokens) if (k[1] != null) t = t.with(k[0], k[1]);
        return t;
    }

    static String rgba(String colour, double alpha) {
        if (colour == null) return null;
        var c = Color.web(colour);
        return String.format(Locale.ROOT, "rgba(%d,%d,%d,%.2f)", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255), Math.round(c.getBlue() * 255), alpha);
    }
}
