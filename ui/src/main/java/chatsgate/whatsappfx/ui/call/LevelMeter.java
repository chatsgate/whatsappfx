package chatsgate.whatsappfx.ui.call;

import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

/** Four small bars showing how loud one side is right now, so the microphone can be seen working before the first word. */
final class LevelMeter {

    static final double[] SHAPE = {0.55, 0.85, 1.0, 0.7};
    static final double TALL = 16;

    final HBox node = new HBox(2);
    final Rectangle[] bars = new Rectangle[SHAPE.length];
    volatile double level;

    LevelMeter(Color colour) {
        node.setAlignment(Pos.BOTTOM_LEFT);
        node.setMinHeight(TALL);
        for (var i = 0; i < bars.length; i++) {
            bars[i] = new Rectangle(4, 3, colour);
            node.getChildren().add(bars[i]);
        }
        draw();
    }

    /** Any thread: an RMS of a frame, 0 to 1. */
    void level(double v) { level = Math.clamp(v, 0, 1); }

    /** FX thread. */
    void draw() {
        var v = Math.sqrt(level);
        for (var i = 0; i < bars.length; i++) bars[i].setHeight(Math.max(3, TALL * Math.min(1, v * SHAPE[i] * 1.6)));
    }

    static double rms(short[] pcm) {
        var sum = 0.0;
        for (var s : pcm) sum += (double) s * s;
        return Math.sqrt(sum / Math.max(1, pcm.length)) / 8000.0;
    }
}
