package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

/** The icons of forwarding (Material Design paths, Apache-2.0, as in {@link Icons}) and the small key caps next to a word. */
final class FwdIcons {

    static final String FORWARD = "M12 8V4l8 8-8 8v-4H4V8z",
            CLOSE = "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z";

    private FwdIcons() {}

    /** An icon of {@code size} pixels in a colour of the theme ({@code ink}: a style class of chat.css). */
    static Node of(String path, double size, String ink) {
        var p = new SVGPath();
        p.setContent(path);
        p.setFill(Color.GRAY);
        p.getStyleClass().add(ink);
        p.setScaleX(size / 24.0);
        p.setScaleY(size / 24.0);
        p.setManaged(false);
        p.setLayoutX(size / 2 - 12);
        p.setLayoutY(size / 2 - 12);
        var box = new StackPane(p);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    static StackPane button(String path, String tip) {
        return Icons.button(of(path, 22, "ink-muted"), tip);
    }

    /** A key cap, as the keys line draws them. */
    static Label key(String name) {
        var k = new Label(name);
        k.getStyleClass().add("fkey-key");
        k.setMinWidth(Region.USE_PREF_SIZE);
        return k;
    }

    /** The accent button of the bar and of "Forward to": an icon (or none), its word and its key. */
    static HBox go(String path, String word, String key, Runnable action) {
        var b = new HBox(8);
        if (path != null) b.getChildren().add(of(path, 20, "ink-on-accent"));
        b.getChildren().addAll(new Label(word), key(key));
        b.getStyleClass().add("select-go");
        b.setAlignment(Pos.CENTER);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setOnMouseClicked(e -> action.run());
        return b;
    }

    /** A search box with the magnifier inside it, as the chat list has. */
    static StackPane search(javafx.scene.control.TextField field) {
        var icon = Icons.of("search", 20, "ink-muted");
        icon.setMouseTransparent(true);
        var s = new StackPane(field, icon);
        StackPane.setAlignment(icon, Pos.CENTER_LEFT);
        StackPane.setMargin(icon, new javafx.geometry.Insets(0, 0, 0, 14));
        return s;
    }
}
