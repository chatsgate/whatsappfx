package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.daemon.transcribe.Engines;
import chatsgate.whatsappfx.ui.KeyHelp;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

import java.util.function.BiFunction;

/** What fills the transcript area before there is anything to read: ringing, connecting, listening (with a level for each side), off. */
final class EmptyState {

    final VBox node = new VBox(14);
    final Label words = new Label();
    final LevelMeter them = new LevelMeter(Color.web("#53bdeb")), me = new LevelMeter(Color.web("#5ee093"));
    final HBox meters;
    final Button keys = new Button(Keys.label("Manage keys…", "F9"));
    final Label help = new Label(KeyHelp.WHAT);
    EmptyKind kind;

    EmptyState(String contact, BiFunction<Boolean, Double, Node> avatars) {
        node.getStyleClass().add("empty");
        node.setAlignment(Pos.CENTER);
        words.getStyleClass().add("empty-words");
        words.setWrapText(true);
        words.setTextAlignment(TextAlignment.CENTER);
        help.getStyleClass().add("empty-words");
        help.setWrapText(true);
        help.setTextAlignment(TextAlignment.CENTER);
        keys.setFocusTraversable(false);
        var a = new HBox(8, avatars.apply(false, 30.0), new VBox(2, label(contact), them.node));
        var b = new VBox(2, label("Me"), me.node);
        b.setAlignment(Pos.CENTER_RIGHT);
        var m = new HBox(8, b, avatars.apply(true, 30.0));
        a.setAlignment(Pos.CENTER_LEFT);
        m.setAlignment(Pos.CENTER_RIGHT);
        meters = new HBox(40, a, m);
        meters.setAlignment(Pos.CENTER);
    }

    static Label label(String s) {
        var l = new Label(s);
        l.getStyleClass().add("empty-name");
        return l;
    }

    void show(EmptyKind k, String contact, String problem) {
        kind = k;
        var icon = CallIcons.of("cc", 40, Color.web("#8696a0"), "ink-dim");
        words.setText(switch (k) {
            case RINGING -> contact + " has not answered yet.\nNothing is sent to Deepgram or Groq before the call is answered.";
            case CONNECTING -> "The words of both of you will appear here\nas soon as the call connects.";
            case LISTENING -> "Listening. What each of you says appears here as you speak:\n" + contact + " on the left, you on the right.";
            case OFF -> Keys.say("Not transcribing. F6 starts it.", "Not transcribing.") + "\nNothing is sent to Deepgram or Groq.";
            case UNAVAILABLE -> "Transcription is not available:\n" + problem;
        });
        node.getChildren().setAll(k == EmptyKind.LISTENING ? meters : icon, words);
        if (noKey(k, problem)) node.getChildren().addAll(help, keys);
    }

    static boolean noKey(EmptyKind k, String problem) { return k == EmptyKind.UNAVAILABLE && Engines.NO_KEY.equals(problem); }

    void draw() {
        them.draw();
        me.draw();
    }
}
