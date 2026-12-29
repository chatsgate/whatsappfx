package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

/** A short message at the bottom of the transcript (copied, line corrected), with the key that undoes it when there is one. */
final class Toast {

    final Label words = new Label(), key = Keys.cap(""), keyWord = new Label();
    final HBox node = new HBox(8, words, key, keyWord);
    final PauseTransition hide = new PauseTransition();

    Toast() {
        node.getStyleClass().add("toast");
        node.setAlignment(Pos.CENTER);
        node.setMaxSize(HBox.USE_PREF_SIZE, HBox.USE_PREF_SIZE);
        keyWord.getStyleClass().add("toast-key-word");
        node.setVisible(false);
        node.setMouseTransparent(false);
        hide.setOnFinished(e -> node.setVisible(false));
    }

    void show(String text, String undoKey, String undoWord, double seconds) {
        words.setText(text);
        var withKey = undoKey != null && Keys.shown();
        key.setText(withKey ? undoKey : "");
        keyWord.setText(withKey ? undoWord : "");
        key.setVisible(withKey);
        key.setManaged(withKey);
        keyWord.setVisible(withKey);
        keyWord.setManaged(withKey);
        node.setVisible(true);
        hide.stop();
        hide.setDuration(Duration.seconds(seconds));
        hide.playFromStart();
    }

    boolean showing() { return node.isVisible(); }
}
