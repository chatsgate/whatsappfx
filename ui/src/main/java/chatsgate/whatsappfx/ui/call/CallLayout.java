package chatsgate.whatsappfx.ui.call;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.*;

import java.util.function.DoubleFunction;

/**
 * Puts the parts of the call window where the layout wants them ({@link LayoutMode}): the same nodes move between the slim header,
 * the classic centre and the wide window's left column; the transcript area is one StackPane with its floating pieces.
 */
final class CallLayout {

    final VBox root = new VBox();
    final CallHeader header;
    final Label name = new Label(), status = new Label();
    final Pill transcribing = new Pill(), audio = new Pill();
    final StackPane face = new StackPane(), center = new StackPane();
    final VBox column = new VBox(10);
    final DoubleFunction<Node> faces;
    LayoutMode mode;
    boolean ended;
    double faceSize;

    CallLayout(CallHeader header, DoubleFunction<Node> faces) {
        this.header = header;
        this.faces = faces;
        root.getStyleClass().add("call-root");
        name.getStyleClass().add("call-name");
        status.getStyleClass().addAll("call-status");
        status.setWrapText(true);
        status.setMaxWidth(300);
        status.setAlignment(Pos.CENTER);
        status.textProperty().bind(header.status.textProperty());
        name.textProperty().bind(header.name.textProperty());
        center.getStyleClass().add("center");
        VBox.setVgrow(center, Priority.ALWAYS);
        column.setAlignment(Pos.TOP_CENTER);
    }

    void face(double s) {
        if (s == faceSize) return;
        faceSize = s;
        face.getChildren().setAll(Faces.ringed(faces.apply(s), s));
    }

    /** Arranges for {@code m}; {@code top} are the strips under the header (banner, edit, find), {@code bottom} the buttons or actions, then the keys. */
    void arrange(LayoutMode m, boolean ended, Node[] top, Node bottom, Node keys, Node summary) {
        mode = m;
        this.ended = ended;
        var classes = root.getStyleClass();
        classes.removeAll("mode-classic", "mode-normal", "mode-narrow", "mode-wide");
        classes.add("mode-" + m.name().toLowerCase(java.util.Locale.ROOT));
        root.setSpacing(m == LayoutMode.CLASSIC ? 14 : 0);
        switch (m) {
            case CLASSIC -> {
                face(112);
                var pills = new FlowPane(6, 2, transcribing.node, audio.node);
                pills.setAlignment(Pos.CENTER);
                root.getChildren().setAll(grow(), face, name, status, pills, grow(), bottom, keys);
                root.setAlignment(Pos.TOP_CENTER);
            }
            case NORMAL, NARROW -> {
                header.size(m == LayoutMode.NARROW ? 30 : 40);
                var kids = new VBox();
                kids.getChildren().add(header.node);
                kids.getChildren().addAll(top);
                if (ended) kids.getChildren().add(summary);
                VBox.setMargin(summary, new Insets(10, 12, 8, 12));
                kids.getChildren().addAll(center, bottom, keys);
                root.getChildren().setAll(kids.getChildren());
                root.setAlignment(Pos.TOP_LEFT);
            }
            case WIDE -> {
                face(ended ? 64 : 96);
                var pills = new FlowPane(6, 2, transcribing.node, audio.node);
                pills.setAlignment(Pos.CENTER);
                column.getChildren().setAll(face, name, status, pills);
                if (ended) column.getChildren().add(summary);
                VBox.setMargin(summary, Insets.EMPTY);
                column.getChildren().addAll(grow(), bottom, keys);
                column.getStyleClass().setAll("wide-left");
                column.setPrefWidth(ended ? 330 : 250);
                column.setMinWidth(ended ? 330 : 250);
                var right = new VBox();
                right.getChildren().addAll(top);
                right.getChildren().add(center);
                HBox.setHgrow(right, Priority.ALWAYS);
                var both = new HBox(column, right);
                VBox.setVgrow(both, Priority.ALWAYS);
                root.getChildren().setAll(both);
            }
        }
        VBox.setMargin(keys, m == LayoutMode.WIDE ? Insets.EMPTY : new Insets(0, 0, 4, 0));
    }

    static Region grow() {
        var r = new Region();
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }
}
