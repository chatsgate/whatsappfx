package chatsgate.whatsappfx.ui.compose;

import chatsgate.whatsappfx.ui.theme.Scale;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import prosefx.view.DocView;

/**
 * The editor as tall as its text: one line when empty, a line more for each line written, up to {@link #MAX}, then it scrolls. Measured
 * after a layout (the text's real wrapping), when something changed or while dictation's words in progress are shown: those are not
 * in the text yet (prosefx draws them as a label over the page, {@code .pm-interim-caret}), so the box grows with them as they come
 * (PRP 0015), and at its limit they are kept in view.
 */
final class ComposeFit {

    static final double MIN = 24, MAX = 168, PAD = 6;

    final DocView view;
    final ScrollPane scroll;
    final Region page, blocks;
    final Runnable pulse = this::afterLayout;
    Node interim;
    boolean due = true, interimShown;
    double extra = -1;

    ComposeFit(DocView view) {
        this.view = view;
        scroll = (ScrollPane) view.getChildren().stream().filter(n -> n instanceof ScrollPane).findFirst().orElseThrow();
        page = (Region) scroll.getContent();
        blocks = (Region) ((Parent) page).getChildrenUnmodifiable().stream().filter(n -> n.getStyleClass().contains("pm-doc")).findFirst().orElseThrow();
        below(0);
        view.widthProperty().addListener((o, was, now) -> again());
        view.sceneProperty().addListener((o, was, now) -> {
            if (was != null) was.removePostLayoutPulseListener(pulse);
            if (now != null) { now.addPostLayoutPulseListener(pulse); again(); }
        });
        size(MIN + 12);
    }

    /** The text or the width changed: measure after the next layout. */
    void again() {
        due = true;
        Platform.requestNextPulse();
    }

    void afterLayout() {
        if (interim == null) interim = view.lookup(".pm-interim-caret");
        var live = interim != null && interim.isVisible();
        if (!due && !live && !interimShown || blocks.getWidth() <= 0) return;
        due = false;
        var in = page.getInsets();
        var text = blocks.prefHeight(blocks.getWidth()) + in.getTop() + PAD;
        var words = live ? page.sceneToLocal(interim.localToScene(interim.getBoundsInLocal())).getMaxY() + PAD : 0;
        // the page must reach below the words in progress, or the scroll pane could not show them once the box is at its limit
        below(live && words > text ? Math.ceil(words - text) : 0);
        if (live) keepInView(words);
        interimShown = live;
        var h = Math.clamp(Math.ceil(Math.max(text, words) + 2), MIN, MAX);
        if (Math.abs(view.getPrefHeight() - h) < 1) return;
        size(h);
        again();
    }

    /** At its limit the box scrolls down to the last of the words in progress. */
    void keepInView(double bottom) {
        var viewport = scroll.getViewportBounds().getHeight();
        var content = page.getHeight();
        if (content <= viewport) return;
        var top = scroll.getVvalue() * (content - viewport);
        if (bottom > top + viewport) scroll.setVvalue(Math.min(1, (bottom - viewport) / (content - viewport)));
    }

    /** Room under the text (the page's own height is the editor's to set): its padding, and as much again as the words in progress need. */
    void below(double extra) {
        if (extra == this.extra && page.getStyle() != null && !page.getStyle().isEmpty()) return;
        this.extra = extra;
        page.setStyle("-fx-padding: 6 4 " + (PAD + extra) + " 4; " + Scale.BODY);
    }

    void size(double h) {
        view.setMinHeight(h);
        view.setPrefHeight(h);
        view.setMaxHeight(h);
    }
}
