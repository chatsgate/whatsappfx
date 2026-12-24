package chatsgate.whatsappfx.ui.chat;

import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.scene.layout.Region;

/** The chat and, at its right, the AI pane while that is open. Too narrow for both, the pane covers the chat until it is closed. */
final class AiDock extends Region {

    static final double CHAT = 380, LEAST = 320, MOST = 420;

    final Region chat, pane;
    /** The pane is over the chat, so the write box cannot be seen. */
    final ReadOnlyBooleanWrapper covers = new ReadOnlyBooleanWrapper();

    AiDock(Region chat, Region pane) {
        this.chat = chat;
        this.pane = pane;
        getChildren().addAll(chat, pane);
        pane.visibleProperty().addListener((o, was, now) -> requestLayout());
    }

    @Override protected double computePrefWidth(double height) { return chat.prefWidth(height); }

    @Override protected double computePrefHeight(double width) { return chat.prefHeight(width); }

    @Override protected double computeMinHeight(double width) { return chat.minHeight(width); }

    @Override protected void layoutChildren() {
        double w = getWidth(), h = getHeight();
        var open = pane.isVisible();
        var over = open && w < CHAT + LEAST;
        var side = !open ? 0 : over ? w : snapSizeX(Math.clamp(w * 0.38, LEAST, MOST));
        chat.resizeRelocate(0, 0, open && !over ? w - side : w, h);
        if (open) pane.resizeRelocate(w - side, 0, side, h);
        covers.set(over);
    }
}
