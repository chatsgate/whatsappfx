package chatsgate.whatsappfx.ui.call;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.*;

import java.util.function.DoubleFunction;

/**
 * The slim top of the call window when it shows the transcript: the other person's face in the number's colour, the name, the
 * clock or what the call is doing, and on the right the privacy indicator with, under it, the always-on "Audio recorded" pill.
 */
final class CallHeader {

    final HBox node = new HBox(10);
    final Label name = new Label(), status = new Label();
    final Pill transcribing = new Pill(), audio = new Pill();
    final VBox pills = new VBox(4, transcribing.node, audio.node);
    final StackPane face = new StackPane();
    final DoubleFunction<Node> faces;
    double faceSize;

    CallHeader(String who, DoubleFunction<Node> faces) {
        this.faces = faces;
        name.setText(who);
        name.getStyleClass().add("head-name");
        status.getStyleClass().add("head-status");
        pills.setAlignment(Pos.CENTER_RIGHT);
        var words = new VBox(1, name, status);
        words.setAlignment(Pos.CENTER_LEFT);
        var grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        node.getStyleClass().add("head");
        node.setAlignment(Pos.CENTER_LEFT);
        node.getChildren().addAll(face, words, grow, pills);
        size(40);
    }

    void size(double s) {
        if (s == faceSize) return;
        faceSize = s;
        face.getChildren().setAll(Faces.ringed(faces.apply(s), s));
    }

    void audio(boolean recorded, boolean narrow) { audio.set(recorded ? narrow ? "Audio" : "Audio recorded" : "", "pill-aud", true, false); }
}
