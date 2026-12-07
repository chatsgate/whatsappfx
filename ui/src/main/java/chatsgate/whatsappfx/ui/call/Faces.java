package chatsgate.whatsappfx.ui.call;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import module java.base;

/** Round faces: an initial on a colour, and the ring in the number's colour round the other person's face. */
final class Faces {

    static final Color THEM = Color.web("#3b7dd8");

    private Faces() {}

    /** A letter (or "Me") on a disc. */
    static StackPane initial(String who, Color back, double size) {
        var disc = new Circle(size / 2, back);
        var word = who.equals("Me") ? "Me" : who.isBlank() ? "?" : who.substring(0, who.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
        var letter = new Label(word);
        var ink = back.getBrightness() > 0.7 && back.getSaturation() < 0.8 ? "#0b1a12" : "#ffffff";
        letter.setStyle("-fx-text-fill: " + ink + "; -fx-font-weight: bold; -fx-font-size: " + Math.round(size * (word.length() > 1 ? 0.36 : 0.42)) + "px;");
        var box = new StackPane(disc, letter);
        box.setMinSize(size, size);
        box.setMaxSize(size, size);
        return box;
    }

    /** {@code face} inside a ring of the number's colour, with a thin gap, as the header shows the other person. */
    static StackPane ringed(Node face, double size) {
        var ring = new Circle(size / 2 + 4);
        ring.getStyleClass().add("face-ring");
        var gap = new Circle(size / 2 + 2);
        gap.getStyleClass().add("face-gap");
        var box = new StackPane(ring, gap, face);
        box.setMinSize(size + 8, size + 8);
        box.setMaxSize(size + 8, size + 8);
        return box;
    }
}
