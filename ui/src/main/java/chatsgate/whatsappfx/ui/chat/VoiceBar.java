package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;

/**
 * The write pill while a voice message is being recorded (PRP 0017), in place of the box: a bin that throws it away, a blinking red dot,
 * the time, how loud it is now, and the keys. When the recording is held (the limit was reached, or the send failed), the dot goes
 * still and the words say what happened.
 */
final class VoiceBar {

    static final double[] SHAPE = {0.45, 0.8, 1.0, 0.75, 0.5};
    static final double TALL = 18;

    final HBox node = new HBox(10);
    final javafx.scene.layout.StackPane bin = Icons.button("bin", 22, "ink-muted", "Delete the voice message (Esc)");
    final Circle dot = new Circle(6);
    final Label time = new Label("0:00"), hint = new Label();
    final HBox meter = new HBox(2);
    final Rectangle[] bars = new Rectangle[SHAPE.length];

    VoiceBar() {
        dot.getStyleClass().add("voice-dot");
        time.getStyleClass().add("voice-time");
        hint.getStyleClass().add("voice-hint");
        meter.setAlignment(Pos.CENTER_LEFT);
        meter.setMinHeight(TALL);
        for (var i = 0; i < bars.length; i++) {
            bars[i] = new Rectangle(4, 3);
            bars[i].getStyleClass().add("voice-level");
            meter.getChildren().add(bars[i]);
        }
        var gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        hint.setMinWidth(0);
        node.getChildren().addAll(bin, dot, time, meter, gap, hint);
        node.setAlignment(Pos.CENTER_LEFT);
        node.getStyleClass().add("voice-bar");
        node.setMinWidth(0);
        HBox.setHgrow(node, Priority.ALWAYS);
        show(false);
    }

    void show(boolean on) {
        node.setVisible(on);
        node.setManaged(on);
    }

    /** While recording: the time, the dot blinking each half second, the level (0 to 1). */
    void recording(long millis, double level) {
        time.setText(clock(millis));
        dot.setOpacity(millis / 500 % 2 == 0 ? 1 : 0.3);
        var v = Math.sqrt(Math.clamp(level, 0, 1));
        for (var i = 0; i < bars.length; i++) bars[i].setHeight(Math.max(3, TALL * Math.min(1, v * SHAPE[i] * 1.6)));
        hint.setText("Recording  ·  Enter sends  ·  Esc deletes");
    }

    /** Recorded and waiting: the length and what to do. */
    void held(long millis, String words) {
        time.setText(clock(millis));
        dot.setOpacity(0.3);
        for (var b : bars) b.setHeight(3);
        hint.setText(words);
    }

    static String clock(long millis) {
        var s = millis / 1000;
        return s / 60 + ":" + String.format("%02d", s % 60);
    }
}
