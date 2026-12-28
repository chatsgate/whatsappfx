package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;

/**
 * The slim bar over the messages of PRP 0019: how many pictures of the loaded messages are not shown and why, a button that wears its
 * key (Shift+F8) to show them all or to stop, the progress while they come, and "Always" for this chat. Only the words give way in a
 * narrow window. {@link ShowPictures} fills it.
 */
final class PicBar {

    static final String KEY = "Shift+F8";
    /** Material's "image" icon. */
    static final String PICTURE = "M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z";

    final Label text = new Label(), key = Keys.cap(KEY);
    final ProgressBar progress = new ProgressBar(0);
    final Button action = new Button();
    final CheckBox always = new CheckBox("Always");
    final HBox node;

    PicBar() {
        var icon = new SVGPath();
        icon.setContent(PICTURE);
        icon.getStyleClass().add("ink-muted");
        icon.setScaleX(0.75);
        icon.setScaleY(0.75);
        text.getStyleClass().add("pics-text");
        text.setMinWidth(0);
        text.setMaxWidth(Double.MAX_VALUE);
        text.setTooltip(Tips.of(KEY + " downloads them into the attachments folder, three at a time, and shows each in its message. Expired: WhatsApp"
                + " no longer has the file. Over the limit: bigger than the attachments limit of Settings; a click on one opens it anyway. Failed: " + KEY + " tries again."));
        HBox.setHgrow(text, Priority.ALWAYS);
        progress.getStyleClass().add("pics-progress");
        progress.setPrefWidth(110);
        action.getStyleClass().add("pics-action");
        action.setGraphic(key);
        action.setMnemonicParsing(false);
        always.getStyleClass().add("pics-always");
        always.setMnemonicParsing(false);
        always.setTooltip(new Tooltip("Always show the pictures of this chat when it opens. Untick to stop; the chat's menu has it too."));
        var group = new Group(icon);
        for (var r : new Region[]{action, always, progress}) r.setMinWidth(Region.USE_PREF_SIZE);
        node = new HBox(10, group, text, progress, action, always);
        node.getStyleClass().add("pics-bar");
        node.setAlignment(Pos.CENTER_LEFT);
        node.setPadding(new Insets(5, 16, 5, 14));
        show(false);
    }

    void show(boolean on) {
        node.setVisible(on);
        node.setManaged(on);
    }

    /** What the bar says; {@code done} below 0 hides the progress. */
    void set(String words, String button, double done) {
        text.setText(words);
        action.setText(button);
        progress.setVisible(done >= 0);
        progress.setManaged(done >= 0);
        if (done >= 0) progress.setProgress(done);
    }
}
