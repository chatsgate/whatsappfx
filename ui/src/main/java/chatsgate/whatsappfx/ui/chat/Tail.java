package chatsgate.whatsappfx.ui.chat;

import javafx.scene.shape.SVGPath;

/** The little tail at the top corner of the first bubble of a run, in the bubble's own colour (8 x 11, outside the bubble). */
final class Tail {

    private Tail() {}

    static SVGPath of(boolean out) {
        var p = new SVGPath();
        p.setContent(out ? "M0 0H5.5C7.1 0 7.9 1.9 6.8 3L0 11Z" : "M8 0H2.5C.9 0 .1 1.9 1.2 3L8 11Z");
        p.getStyleClass().add(out ? "tail-out" : "tail-in");
        return p;
    }
}
