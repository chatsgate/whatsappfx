package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * Following the newest line: while the transcript is at the bottom it stays there; the moment the person scrolls up it stops, the
 * text under their eyes stays put whatever changes above it (a better text arriving, a line growing), and a pill counts the new
 * lines below. End, or a click on the pill, goes back down and follows again.
 */
final class Follow {

    static final double SLACK = 6;

    final ScrollPane pane;
    final VBox content;
    final Label count = new Label();
    final HBox pill;
    boolean following = true, ours;
    int unseen;

    Follow(ScrollPane pane, VBox content) {
        this.pane = pane;
        this.content = content;
        var key = Keys.cap("End");
        pill = new HBox(7, CallIcons.of("down", 16, Color.web("#0b1a12"), "ink-on-accent"), count, key);
        pill.getStyleClass().add("jump");
        pill.setAlignment(Pos.CENTER);
        pill.setMaxSize(HBox.USE_PREF_SIZE, HBox.USE_PREF_SIZE);
        pill.setOnMouseClicked(e -> jump());
        pill.setVisible(false);
        pane.vvalueProperty().addListener((o, was, now) -> { if (!ours) user(); });
    }

    /** Applies a change to the stream, keeping the bottom in view while following, otherwise keeping the reader's place. */
    void change(Runnable apply, int newLines) {
        ours = true;
        try {
            var anchor = following ? null : top();
            var y0 = anchor == null ? 0 : anchor.getBoundsInParent().getMinY();
            var s0 = scrollY();
            apply.run();
            pane.applyCss();
            pane.layout();
            if (following) pane.setVvalue(pane.getVmax());
            else {
                if (anchor != null && anchor.getParent() == content) scrollTo(s0 + anchor.getBoundsInParent().getMinY() - y0);
                unseen += newLines;
            }
        } finally {
            ours = false;
        }
        showPill();
    }

    void user() {
        following = scrollY() >= max() - SLACK;
        if (following) unseen = 0;
        showPill();
    }

    void jump() {
        following = true;
        unseen = 0;
        ours = true;
        pane.applyCss();
        pane.layout();
        pane.setVvalue(pane.getVmax());
        ours = false;
        showPill();
    }

    /** Scrolls by {@code px} (Page Up, wheel-like keys); scrolling up stops following. */
    void by(double px) {
        scrollTo(scrollY() + px);
        user();
    }

    /** Brings a node of the stream into view without moving more than needed. */
    void reveal(Node n) {
        var b = content.sceneToLocal(n.localToScene(n.getBoundsInLocal()));
        if (b == null) return;
        var view = pane.getViewportBounds().getHeight();
        var y = scrollY();
        if (b.getMinY() < y) scrollTo(b.getMinY() - 8);
        else if (b.getMaxY() > y + view) scrollTo(b.getMaxY() - view + 8);
        user();
    }

    void showPill() {
        pill.setVisible(!following && unseen > 0);
        count.setText(unseen == 1 ? "1 new line" : unseen + " new lines");
    }

    Node top() {
        var y = scrollY();
        for (var n : content.getChildren()) if (n.getBoundsInParent().getMaxY() > y) return n;
        return null;
    }

    double max() { return Math.max(0, content.getHeight() - pane.getViewportBounds().getHeight()); }

    double scrollY() { return pane.getVvalue() / Math.max(1e-9, pane.getVmax()) * max(); }

    void scrollTo(double y) {
        var m = max();
        var was = ours;
        ours = true;
        pane.setVvalue(m <= 0 ? 0 : Math.clamp(y / m, 0, 1) * pane.getVmax());
        ours = was;
    }
}
