package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/** A round call button with its word under it, as WhatsApp's: grey, white while switched on, red for hanging up. */
final class CallButton {

    static final double SIZE = 56;

    final VBox node = new VBox(6);
    final StackPane disc = new StackPane();
    final Label caption = new Label();
    final Circle back = new Circle(SIZE / 2);
    final boolean red;
    Runnable action = () -> {};
    String icon;
    boolean on;
    double size = SIZE;

    CallButton(String icon, String word, boolean red) {
        this.red = red;
        disc.getChildren().add(back);
        disc.setMinSize(SIZE, SIZE);
        disc.setMaxSize(SIZE, SIZE);
        disc.getStyleClass().add("call-disc");
        disc.setOnMouseClicked(e -> { if (!node.isDisabled()) action.run(); });
        caption.getStyleClass().add("call-caption");
        node.setAlignment(Pos.CENTER);
        node.getChildren().addAll(disc, caption);
        node.disabledProperty().addListener((o, was, now) -> node.setOpacity(now ? 0.4 : 1));
        look(icon, word, false);
    }

    CallButton onPress(Runnable r) {
        action = r;
        return this;
    }

    CallButton tip(String text) {
        Tips.on(disc, (text));
        return this;
    }

    /** The disc's size (56 in the small window, 46 beside a transcript, 40 in a narrow one) and whether its word shows. */
    void resize(double s, boolean words) {
        caption.setVisible(words);
        caption.setManaged(words);
        if (s == size) return;
        size = s;
        back.setRadius(s / 2);
        disc.setMinSize(s, s);
        disc.setMaxSize(s, s);
        look(icon, caption.getText(), on);
    }

    void look(String icon, String word, boolean on) {
        this.icon = icon;
        this.on = on;
        back.setFill(red ? Color.web("#ea0038") : on ? Color.web("#f7f8fa") : Color.web("#3b4a54"));
        back.getStyleClass().setAll(red ? "disc-red" : on ? "disc-on" : "disc-off");
        var ink = on && !red ? Color.web("#111b21") : Color.web("#f7f8fa");
        if (disc.getChildren().size() > 1) disc.getChildren().remove(1);
        disc.getChildren().add(CallIcons.of(icon, Math.round(size * 0.46), ink, red ? "disc-ink-red" : on ? "disc-ink-on" : "disc-ink"));
        caption.setText(word);
    }
}
