package chatsgate.whatsappfx.ui.call;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.*;

import java.util.function.DoubleFunction;

/**
 * The slim top of the call window when it shows the transcript: the other person's face in the number's colour, the name, the
 * clock or what the call is doing, and under it one quiet line: the privacy indicator and, while it is recorded, "Audio recorded".
 */
final class CallHeader {

    final HBox node = new HBox(10);
    final Label name = new Label(), status = new Label();
    final Pill transcribing = new Pill(), audio = new Pill();
    final HBox pills = new HBox(6, transcribing.node, audio.node);
    final StackPane face = new StackPane();
    final DoubleFunction<Node> faces;
    double faceSize;

    CallHeader(String who, DoubleFunction<Node> faces) {
        this.faces = faces;
        name.setText(who);
        name.getStyleClass().add("head-name");
        status.getStyleClass().add("head-status");
        pills.setAlignment(Pos.CENTER_LEFT);
        var words = new VBox(1, name, status, pills);
        words.setAlignment(Pos.CENTER_LEFT);
        node.getStyleClass().add("head");
        node.setAlignment(Pos.CENTER_LEFT);
        node.getChildren().addAll(face, words);
        size(40);
    }

    void size(double s) {
        if (s == faceSize) return;
        faceSize = s;
        face.getChildren().setAll(Faces.ringed(faces.apply(s), s));
    }

    /** "Audio recorded" after the indicator on its line, or with a dot of its own when there is none; the line's dot is red meanwhile. */
    static void audio(Pill transcribing, Pill audio, boolean recorded, boolean narrow) {
        var after = transcribing.node.isVisible();
        audio.set(recorded ? (after ? "·  " : "") + (narrow ? "Audio" : "Audio recorded") : "", "pill-aud", !after, false);
        if (recorded && after) { // one dot for the line, also when the indicator has none of its own
            transcribing.dot.setVisible(true);
            transcribing.dot.setManaged(true);
        }
        transcribing.node.getStyleClass().remove("recording");
        if (recorded) transcribing.node.getStyleClass().add("recording");
    }
}
