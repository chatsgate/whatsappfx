package chatsgate.whatsappfx.ui.call;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/** A rounded status pill with an optional dot, which pulses while something is being sent or written. */
final class Pill {

    final HBox node = new HBox(6);
    final Circle dot = new Circle(4);
    final Label text = new Label();
    final FadeTransition pulse = new FadeTransition(Duration.millis(800), dot);
    String style = "";

    Pill() {
        node.getStyleClass().add("pill");
        node.setAlignment(Pos.CENTER_LEFT);
        node.setMaxSize(HBox.USE_PREF_SIZE, HBox.USE_PREF_SIZE);
        dot.getStyleClass().add("pill-dot");
        text.getStyleClass().add("pill-text");
        node.getChildren().addAll(dot, text);
        pulse.setFromValue(1);
        pulse.setToValue(0.25);
        pulse.setAutoReverse(true);
        pulse.setCycleCount(Animation.INDEFINITE);
    }

    void set(String words, String style, boolean withDot, boolean pulsing) {
        text.setText(words);
        if (!style.equals(this.style)) {
            node.getStyleClass().remove(this.style);
            node.getStyleClass().add(style);
            this.style = style;
        }
        dot.setVisible(withDot);
        dot.setManaged(withDot);
        if (pulsing && pulse.getStatus() != Animation.Status.RUNNING) pulse.play();
        if (!pulsing) {
            pulse.stop();
            dot.setOpacity(1);
        }
        node.setVisible(!words.isEmpty());
        node.setManaged(!words.isEmpty());
    }
}
