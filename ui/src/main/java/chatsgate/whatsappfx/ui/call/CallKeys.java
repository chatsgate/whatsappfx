package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;

import module java.base;

/**
 * The call window's keys, single keys only, drawn as a row along the bottom as the chat window draws its own. What the row shows
 * changes with the state of the call ({@link #show}); a key can be bound without being shown, and a hint shown without a binding.
 */
final class CallKeys {

    private static final Set<String> BUTTONS = Set.of("F2", "F4", "F6", "Esc");

    final Map<KeyCode, Runnable> actions = new LinkedHashMap<>();
    final Map<String, String> labels = new HashMap<>();
    final FlowPane bar = new FlowPane(13, 5);
    List<String> shown = List.of();

    CallKeys() {
        bar.getStyleClass().add("call-keys");
        bar.setAlignment(Pos.CENTER);
    }

    CallKeys bind(KeyCode key, String label, Runnable action) {
        actions.put(key, action);
        labels.put(name(key), label);
        return this;
    }

    CallKeys hint(String key, String label) {
        labels.put(key, label);
        return this;
    }

    void label(KeyCode key, String label) { labels.put(name(key), label); }

    void show(String... keys) {
        var want = List.of(keys);
        var named = Keys.shown();
        var texts = want.stream().map(k -> k + "=" + labels.get(k) + named).toList();
        if (texts.equals(shown)) return;
        shown = texts;
        bar.getChildren().clear();
        for (var k : want) {
            var key = Keys.cap(k);
            var l = new Label(labels.getOrDefault(k, ""));
            l.getStyleClass().add("call-key-label");
            var chip = new HBox(5, key, l);
            chip.setAlignment(Pos.CENTER_LEFT);
            var code = actions.keySet().stream().filter(c -> name(c).equals(k)).findFirst();
            code.ifPresent(c -> {
                chip.getStyleClass().add("key-chip");
                chip.setOnMouseClicked(e -> actions.get(c).run());
                Tips.on(chip, labels.getOrDefault(k, ""), k);
            });
            // with keys hidden only what has no button of its own stays, as words to click: mute, hang up and the transcript have theirs
            var on = named || code.isPresent() && !BUTTONS.contains(k);
            chip.setVisible(on);
            chip.setManaged(on);
            bar.getChildren().add(chip);
        }
        var any = bar.getChildren().stream().anyMatch(javafx.scene.Node::isVisible);
        bar.setVisible(any);
        bar.setManaged(any);
    }

    /** Runs the action of a plain key (no Ctrl, Alt, Shift); true when it had one. */
    boolean handle(KeyEvent e) {
        var action = actions.get(e.getCode());
        if (action == null || e.isAltDown() || e.isControlDown() || e.isShiftDown() || e.isMetaDown()) return false;
        action.run();
        e.consume();
        return true;
    }

    static String name(KeyCode k) {
        return switch (k) {
            case ESCAPE -> "Esc";
            case PAGE_UP -> "PgUp";
            case PAGE_DOWN -> "PgDn";
            default -> k.getName();
        };
    }
}
