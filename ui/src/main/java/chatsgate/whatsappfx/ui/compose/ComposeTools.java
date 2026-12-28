package chatsgate.whatsappfx.ui.compose;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Separator;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import prosefx.view.EditorAction;
import prosefx.view.embed.MarkdownEditor;
import prosefx.writer.Writer;

import module java.base;

import static prosefx.view.EditorAction.*;

/**
 * One slim row under the write pill: the marks WhatsApp has (bold, italic, strike, monospace, the two lists), then the writer's
 * dictation (F3, stop, microphone, speech service and key) and spelling (Shift+F7), and what it is doing. Reading aloud is left out,
 * as fxterm does: F9 belongs to the WhatsApp app here. In a narrow window the writer's part goes to a second line, whole.
 */
final class ComposeTools {

    static final Set<EditorAction> KEEP = EnumSet.of(BOLD, ITALIC, STRIKE, CODE, BULLETS, NUMBERS);

    private ComposeTools() {}

    static FlowPane of(MarkdownEditor md, Writer writer) {
        var omit = EnumSet.complementOf(EnumSet.copyOf(KEEP)).toArray(EditorAction[]::new);
        var marks = (Pane) md.toolbar(omit);
        while (!marks.getChildren().isEmpty() && marks.getChildren().getLast() instanceof Separator) marks.getChildren().removeLast();
        var bar = (Pane) writer.bar();
        var seps = new ArrayList<Integer>();
        for (var i = 0; i < bar.getChildren().size(); i++) if (bar.getChildren().get(i) instanceof Separator) seps.add(i);
        if (seps.size() >= 2) bar.getChildren().subList(seps.get(0), seps.get(1)).clear();
        var sep = new Separator(Orientation.VERTICAL);
        sep.setPrefHeight(18);
        // one line while it fits: a FlowPane would otherwise ask for its own fixed width, not for that of what it holds
        var row = new FlowPane(marks, sep, bar) {
            @Override protected void layoutChildren() {
                sep.setVisible(getWidth() >= computePrefWidth(-1) - 0.5); // wrapped, it would hang at the first line's end
                super.layoutChildren();
            }

            @Override protected double computePrefWidth(double height) {
                var in = getInsets();
                return Math.ceil(getManagedChildren().stream().mapToDouble(c -> c.prefWidth(-1)).sum()) + in.getLeft() + in.getRight();
            }
        };
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("compose-tools");
        row.setMinWidth(0);
        row.setMaxWidth(Region.USE_PREF_SIZE);
        return row;
    }

    /** The writer's own dictate button (the first of its bar) goes through the app, as F3 does, so a missing key is explained. */
    static void guard(Pane row, Runnable dictate) {
        if (row.getChildren().getLast() instanceof Pane bar && !bar.getChildren().isEmpty() && bar.getChildren().getFirst() instanceof Button b)
            b.setOnAction(e -> dictate.run());
    }

    /** Dictation is on: the writer's stop button is enabled exactly then (it has no property of its own to watch). */
    static ObservableBooleanValue dictating(Pane row) {
        return row.lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && b.getTooltip() != null && "Stop dictation".equals(b.getTooltip().getText()))
                .findFirst().<ObservableBooleanValue>map(n -> n.disabledProperty().not()).orElseGet(() -> new SimpleBooleanProperty(false));
    }
}
