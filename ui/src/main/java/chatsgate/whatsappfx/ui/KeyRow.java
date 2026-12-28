package chatsgate.whatsappfx.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;

import module java.base;

/**
 * A row of keys along the bottom of a window, a small cap and a word each, every one also clickable (PRP 002W: one row for the
 * Settings, the command-line access and the link windows, where three looks stood before). {@link #add} only draws, for a window
 * with a key handler of its own; {@link #bind} also runs the action on its key once the row is put on a scene ({@link #on}), a key
 * with Ctrl, Alt or Shift held left alone. The row shows or not by {@link Keys#shown}; the keys work either way.
 */
public final class KeyRow {

    public final FlowPane bar = new FlowPane(16, 6);
    private final Map<KeyCode, Runnable> actions = new LinkedHashMap<>();

    public KeyRow() {
        bar.getStyleClass().add("key-row");
        bar.setAlignment(Pos.CENTER_LEFT);
        Keys.show(bar);
    }

    public KeyRow bind(KeyCode key, String words, Runnable action) {
        actions.put(key, action);
        return add(key == KeyCode.ESCAPE ? "Esc" : key.getName(), words, action);
    }

    /** The bound keys act in {@code scene}, before any control sees them, and the row follows the setting until the window closes. */
    public KeyRow on(Scene scene, javafx.stage.Window window) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            var a = actions.get(e.getCode());
            if (a == null || e.isAltDown() || e.isControlDown() || e.isShiftDown() || e.isMetaDown()) return;
            a.run();
            e.consume();
        });
        Keys.watch(window, () -> Keys.show(bar));
        return this;
    }

    public KeyRow add(String key, String words, Runnable action) {
        var k = new Label(key);
        k.getStyleClass().add("key-cap");
        var l = new Label(words);
        l.getStyleClass().add("key-word");
        var chip = new HBox(6, k, l);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("key-chip");
        for (var n : new Region[]{k, l, chip}) n.setMinWidth(Region.USE_PREF_SIZE);
        chip.setOnMouseClicked(e -> action.run());
        bar.getChildren().add(chip);
        return this;
    }
}
