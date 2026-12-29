package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.ui.open.Opener;
import java.nio.file.Path;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import module java.base;

/**
 * A call as one row, the way WhatsApp shows it in a chat: a round icon (red for a missed call), "Missed voice call" or "Voice call",
 * and under it the direction and the length, or "No answer". A call taken on this PC and recorded also offers its recording and its
 * transcript; a click opens each in the program chosen for its kind of file, else the
 * system's ({@link Opener}); the message's menu chooses it.
 */
final class CallBox extends VBox {

    final StackPane disc = new StackPane();
    final Label title = new Label(), detail = new Label();
    final Label recording = link("▶ Recording"), transcript = link("Transcript");
    final HBox files = new HBox(14, recording, transcript);
    String audio, notes;

    CallBox(Config config, Consumer<String> say) {
        super(6);
        disc.getStyleClass().add("call-disc");
        disc.setMinSize(36, 36);
        disc.setMaxSize(36, 36);
        title.getStyleClass().add("call-title");
        detail.getStyleClass().add("call-detail");
        var head = new HBox(10, disc, new VBox(1, title, detail));
        head.setAlignment(Pos.CENTER_LEFT);
        files.setPadding(new javafx.geometry.Insets(0, 0, 0, 46));
        getChildren().addAll(head, files);
        getStyleClass().add("msg-call");
        setMinWidth(220);
        recording.setOnMouseClicked(e -> open(config, audio, say));
        transcript.setOnMouseClicked(e -> open(config, notes, say));
    }

    void set(Msg m) {
        var c = m.call();
        var video = "video".equals(c.media());
        var missed = "missed".equals(c.outcome());
        disc.getChildren().setAll(Icons.of(video ? "video" : "call", 18, missed ? "ink-missed" : "ink-call"));
        var text = String.valueOf(m.text());
        var dot = text.indexOf(" · ");
        title.setText(dot < 0 ? text : text.substring(0, dot));
        var arrow = "out".equals(c.direction()) ? "↗ " : "↙ ";
        var outcome = String.valueOf(c.outcome());
        detail.setText(arrow + (dot >= 0 ? text.substring(dot + 3) : outcome.equals("ringing") ? "Ringing" : Keys.say("Call back: F7", "Call back")));
        detail.getStyleClass().setAll("call-detail");
        if (missed) detail.getStyleClass().add("call-missed");
        audio = c.audio();
        notes = c.transcript();
        show(recording, audio != null);
        show(transcript, notes != null);
        show(files, audio != null || notes != null);
    }

    static void show(javafx.scene.Node n, boolean on) {
        n.setVisible(on);
        n.setManaged(on);
    }

    static Label link(String text) {
        var l = new Label(text);
        l.getStyleClass().add("call-link");
        l.setCursor(Cursor.HAND);
        return l;
    }

    static void open(Config config, String file, Consumer<String> say) {
        if (file != null) Opener.open(config, Path.of(file), say);
    }
}
