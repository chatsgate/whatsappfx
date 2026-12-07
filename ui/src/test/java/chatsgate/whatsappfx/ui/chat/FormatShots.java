package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.text.FontPosture;
import javafx.scene.text.Text;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** PRP 0014: how a message's words are drawn in the open chat, read back from the cells for the checks of FormatPreview. */
public final class FormatShots {

    private FormatShots() {}

    /** The drawn cell of the message whose text contains {@code words}, or null. */
    static MessageCell cell(Hub h, String words) {
        return ChatWindow.current(h).pane.view.lookupAll(".list-cell").stream()
                .filter(n -> n instanceof MessageCell c && c.getItem() != null && c.isVisible() && c.getItem().text() != null && c.getItem().text().contains(words))
                .map(n -> (MessageCell) n).findFirst().orElse(null);
    }

    /** Every piece of that message's words as drawn: the text, then b (bold), i (italic), s (struck), m (monospace), c (code chip). */
    public static List<String> pieces(Hub h, String words) throws Exception {
        return fx(() -> {
            var c = cell(h, words);
            if (c == null) return List.<String>of();
            var out = new ArrayList<String>();
            collect(c.body, out);
            return out;
        });
    }

    static void collect(Node n, List<String> out) {
        if (n instanceof Text t) {
            if (t.getText().isBlank()) return;
            var f = t.getFont();
            var style = f.getStyle().toLowerCase(Locale.ROOT);
            out.add(t.getText().strip() + "|" + (style.contains("bold") ? "b" : "") + (style.contains("italic") || style.contains("oblique") ? "i" : "")
                    + (t.isStrikethrough() ? "s" : "") + (f.getFamily().toLowerCase(Locale.ROOT).contains("consolas") ? "m" : ""));
            return;
        }
        if (n instanceof Label l && l.getStyleClass().contains("wa-code")) { out.add(l.getText() + "|c"); return; }
        if (n instanceof javafx.scene.Parent p) for (var k : p.getChildrenUnmodifiable()) collect(k, out);
    }

    /** How many nodes of this style class that message's words hold. */
    public static int count(Hub h, String words, String styleClass) throws Exception {
        return fx(() -> {
            var c = cell(h, words);
            return c == null ? -1 : c.body.lookupAll("." + styleClass).size();
        });
    }

    /** The whole text of that message's words as drawn, joined. */
    public static String drawn(Hub h, String words) throws Exception {
        return fx(() -> {
            var c = cell(h, words);
            if (c == null) return null;
            var sb = new StringBuilder();
            text(c.body, c.spacer, sb);
            return sb.toString();
        });
    }

    static void text(Node n, Text spacer, StringBuilder sb) {
        if (n instanceof Text t) { if (t != spacer) sb.append(t.getText()); return; }
        if (n instanceof Label l) { sb.append(l.getText()); return; }
        if (n instanceof javafx.scene.Parent p) for (var k : p.getChildrenUnmodifiable()) text(k, spacer, sb);
    }

    /** How far that message's bubble ends inside the message list's right edge (negative: it runs past it), and its width. */
    public static double[] bubbleFit(Hub h, String words) throws Exception {
        return fx(() -> {
            var c = cell(h, words);
            if (c == null) return null;
            var list = ChatWindow.current(h).pane.view;
            var b = c.bubble.localToScene(c.bubble.getLayoutBounds());
            var l = list.localToScene(list.getLayoutBounds());
            var t = c.body.localToScene(c.body.getLayoutBounds());
            return new double[]{l.getMaxX() - b.getMaxX(), b.getWidth(), b.getMaxX() - t.getMaxX()};
        });
    }

    /** Scrolls the open chat so the message with these words is in view. */
    public static void show(Hub h, String words) throws Exception {
        fx(() -> {
            var items = ChatWindow.current(h).pane.items;
            for (var i = 0; i < items.size(); i++) if (items.get(i).text() != null && items.get(i).text().contains(words)) { ChatWindow.current(h).pane.view.scrollTo(i); break; }
            return null;
        });
        ChatShots.settle(h);
    }

    /** Whether the italic font is a real italic face (Roboto ships here in regular and bold only). */
    public static String italicFace() throws Exception {
        return fx(() -> {
            var t = new Text("x");
            t.setStyle("-fx-font-family: 'Roboto'; -fx-font-style: italic;");
            new javafx.scene.Scene(new javafx.scene.Group(t)).getRoot().applyCss();
            return t.getFont().getName() + " / posture " + (t.getFont().getStyle().toLowerCase(Locale.ROOT).contains("italic") ? FontPosture.ITALIC : FontPosture.REGULAR);
        });
    }
}
