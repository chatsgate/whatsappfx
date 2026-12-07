package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import module java.base;

/**
 * The Dark / Light choice of Settings, General (PRP 000Z: a manual switch, Windows' own mode is not followed): two halves, the
 * chosen one in the number's colour, and its key F6. The same choice is in the tray menu.
 */
final class ThemeRow {

    private ThemeRow() {}

    static void add(SettingsWindow w, List<Node> rows, List<SettingsWindow.Act> acts) {
        var key = new Label("F6");
        key.getStyleClass().add("row-key");
        key.setMinWidth(Region.USE_PREF_SIZE);
        var trailing = new HBox(10, choice(w::refresh), key);
        trailing.setAlignment(Pos.CENTER_RIGHT);
        trailing.setFillHeight(false);
        trailing.setMinWidth(Region.USE_PREF_SIZE);
        rows.add(SettingsWindow.row("Theme", "Dark or light, for every window and every number. It changes at once.", trailing, false));
        acts.add(new SettingsWindow.Act(KeyCode.F6, "Dark / Light", () -> { Theme.toggle(); w.say("Theme: " + Theme.label() + "."); w.refresh(); }));
    }

    /** The two halves; a click on one chooses it. {@code after} runs once the theme is set. */
    static Node choice(Runnable after) {
        var box = new HBox();
        box.getStyleClass().add("theme-switch");
        box.setMinWidth(Region.USE_PREF_SIZE);
        box.setMaxHeight(Region.USE_PREF_SIZE);
        for (var dark : new boolean[]{true, false}) {
            var half = new Label(dark ? "Dark" : "Light");
            half.getStyleClass().add("theme-choice");
            half.setMinWidth(Region.USE_PREF_SIZE);
            if (dark == Theme.dark()) half.getStyleClass().add("on");
            half.setOnMouseClicked(e -> { e.consume(); Theme.set(dark); after.run(); });
            box.getChildren().add(half);
        }
        return box;
    }
}
