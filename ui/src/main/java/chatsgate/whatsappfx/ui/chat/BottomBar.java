package chatsgate.whatsappfx.ui.chat;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * The line along the bottom of the chats window (PRP 002D): the F-keys and the memory figure, each shown only when chosen in Settings,
 * both off by default. With neither the line takes no room, and what it would say about an action (sending, sent, NOT sent) shows for a
 * few seconds in {@link #note}, over the chat list. The keys work whether they are shown or not.
 */
final class BottomBar {

    final HBox foot;
    final Label note = new Label();
    final MemoryChip memory = new MemoryChip();
    final Node keys;
    final Label status;
    private final PauseTransition fade = new PauseTransition(Duration.seconds(6));

    BottomBar(Node keys, Label status) {
        this.keys = keys;
        this.status = status;
        var grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        foot = new HBox(16, memory, keys, grow, status);
        foot.setAlignment(Pos.CENTER_LEFT);
        foot.setMinHeight(34);
        foot.setPrefHeight(34);
        foot.setPadding(new Insets(0, 16, 0, 20));
        foot.getStyleClass().add("foot");
        note.getStyleClass().add("bottom-note");
        note.setMouseTransparent(true);
        note.setWrapText(true);
        note.setMaxWidth(340);
        note.visibleProperty().bind(note.textProperty().isNotEmpty());
        fade.setOnFinished(e -> note.setText(""));
        status.textProperty().addListener((o, was, now) -> say(now));
        show(false, false);
    }

    void show(boolean showKeys, boolean showMemory) {
        visible(keys, showKeys);
        visible(memory, showMemory);
        visible(foot, showKeys || showMemory);
        memory.run(showMemory);
        if (foot.isVisible()) note.setText("");
    }

    /** A failure stays until the next thing is said; the resting line ("120 chats") is not news. */
    private void say(String text) {
        if (foot.isVisible()) return;
        fade.stop();
        var t = text == null || text.matches("\\d+ chats") ? "" : text;
        note.setText(t);
        if (!t.isEmpty() && !t.startsWith("NOT ") && !t.startsWith("Not ") && !t.contains("FAILED")) fade.playFromStart();
    }

    void close() {
        fade.stop();
        memory.run(false);
    }

    private static void visible(Node n, boolean on) {
        n.setVisible(on);
        n.setManaged(on);
    }
}
