package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;

/**
 * A number on the rail of the chats window: a disc in that number's colour (lighter at the top), the first letter of its name in
 * the dark ink the theme gives text on a number colour, and for the window's own number a ring in the text colour, set off from
 * the disc by the frame's wash. A click opens that number's window.
 */
final class NumberBadge {

    private NumberBadge() {}

    static StackPane of(Hub hub, boolean current, double size, Runnable jump) {
        var r = Theme.roles(hub.colour());
        var t = hub.title();
        var letter = new Label(t.isBlank() ? "?" : t.substring(0, t.offsetByCodePoints(0, 1)).toUpperCase());
        letter.getStyleClass().add("number-letter");
        letter.setStyle("-fx-text-fill: " + r.get("onAcc") + ";");
        var box = new StackPane(letter);
        box.getStyleClass().add("number-badge");
        box.setAlignment(Pos.CENTER);
        var radius = size / 2;
        var disc = "linear-gradient(to bottom, " + r.get("accTop") + ", " + r.get("acc") + ")";
        box.setStyle(current
                ? "-fx-background-color: -wa-text, -wa-frame, " + disc + "; -fx-background-insets: -4.5, -2, 0; -fx-background-radius: " + (radius + 4.5) + ", " + (radius + 2) + ", " + radius + ";"
                : "-fx-background-color: " + disc + "; -fx-background-radius: " + radius + ";");
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        Tips.on(box, t + (hub.ownUser() == null ? "  (not linked)" : "  +" + hub.ownUser()) + (current ? "  (this window)" : "  (F4: next number)"));
        box.setOnMouseClicked(e -> jump.run());
        return box;
    }
}
