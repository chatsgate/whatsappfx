package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.format.Block;
import chatsgate.whatsappfx.ui.format.Kind;
import chatsgate.whatsappfx.ui.format.WhatsappFormat;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextFlow;

import module java.base;

/**
 * A message's words as WhatsApp draws them (PRP 0014): lines of text, items with their bullet or number hanging to the left of the
 * text (nested ones further in), quotes behind a bar, ``` blocks in monospace on a tint; inside each, the marks of {@link Runs}. The
 * time's corner room goes at the end of the last line ({@link #last}).
 */
final class MessageBody extends VBox {

    static final double INDENT = 14;

    TextFlow last;

    MessageBody() {
        setMinWidth(0);
        setSpacing(1);
        setFillWidth(true);
    }

    /** {@code formatted} false: the words as they are (a deleted message's note). */
    MessageBody set(String text, String style, boolean formatted) {
        var base = "-fx-fill: -wa-body; " + style;
        var kids = new ArrayList<Node>();
        if (!formatted) kids.add(last = new RichText(0).set(text, style));
        else build(WhatsappFormat.parse(text), base, kids);
        if (kids.isEmpty()) kids.add(last = flow(Runs.texts("", base)));
        getChildren().setAll(kids);
        return this;
    }

    void build(List<Block> blocks, String base, List<Node> out) {
        for (var i = 0; i < blocks.size(); ) {
            var b = blocks.get(i);
            var j = i + 1;
            if (b.kind() == Kind.TEXT || b.kind() == Kind.QUOTE) while (j < blocks.size() && blocks.get(j).kind() == b.kind()) j++;
            var group = blocks.subList(i, j);
            out.add(switch (b.kind()) {
                case TEXT -> last = lines(group, base);
                case QUOTE -> quote(lines(group, base));
                case BULLET, NUMBER -> item(b, base);
                case CODE -> code(b, base);
            });
            i = j;
        }
    }

    /** Lines one under the other in one flow, as typed. */
    static TextFlow lines(List<Block> group, String base) {
        var nodes = new ArrayList<Node>();
        for (var k = 0; k < group.size(); k++) {
            if (k > 0) nodes.add(Runs.text("\n", base));
            nodes.addAll(Runs.nodes(group.get(k).runs(), base, true));
        }
        return flow(nodes);
    }

    HBox item(Block b, String base) {
        var marker = new TextFlow(Runs.text(b.marker(), base));
        marker.getStyleClass().add(TextSelect.MARKER);
        marker.setMinWidth(INDENT); // a bullet hangs in a column of its own; "10." is wider than that and takes what it needs
        var words = last = flow(Runs.nodes(b.runs(), base, true));
        HBox.setHgrow(words, Priority.ALWAYS);
        var row = new HBox(2, marker, words);
        row.setAlignment(Pos.TOP_LEFT);
        row.setPadding(new javafx.geometry.Insets(0, 0, 0, 4 + INDENT * b.level()));
        return row;
    }

    HBox quote(TextFlow words) {
        last = words;
        var bar = new Region();
        bar.getStyleClass().add("wa-quote-bar");
        bar.setMinWidth(3);
        bar.setMaxWidth(3);
        HBox.setHgrow(words, Priority.ALWAYS);
        var row = new HBox(8, bar, words);
        row.getStyleClass().add("wa-quote");
        return row;
    }

    VBox code(Block b, String base) {
        var words = last = flow(Runs.nodes(b.runs(), base, true));
        var box = new VBox(words);
        box.getStyleClass().add("wa-code-block");
        return box;
    }

    /**
     * The time's room at the end of the last line. With Arabic or Hebrew words the bidi rules would carry that room to their left
     * (a line that starts right to left ends on the left, and digits after Arabic letters read as Arabic numbers), and the time would
     * sit over the words: a left-to-right mark at the line's start and one before the room keep it on the right, under the time.
     */
    void corner(javafx.scene.text.Text spacer, String text) {
        if (rtl(text)) {
            last.getChildren().addFirst(room());
            last.getChildren().add(room());
        }
        spacer.getProperties().put(TextSelect.ROOM, true);
        last.getChildren().add(spacer);
    }

    /** A left-to-right mark: it takes a place in the flow and is never copied. */
    static javafx.scene.text.Text room() {
        var t = new javafx.scene.text.Text("\u200e");
        t.getProperties().put(TextSelect.ROOM, true);
        return t;
    }

    static boolean rtl(String s) {
        return s != null && s.codePoints().map(Character::getDirectionality)
                .anyMatch(d -> d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC);
    }

    static TextFlow flow(List<? extends Node> nodes) {
        var f = new TextFlow();
        f.setMinWidth(0);
        f.getChildren().setAll(nodes);
        return f;
    }
}
