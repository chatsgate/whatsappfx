package chatsgate.whatsappfx.ui.compose;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import prosefx.view.EditorAction;
import prosefx.view.embed.MarkdownEditor;
import prosefx.writer.Writer;

import module java.base;

import static prosefx.view.EditorAction.*;

/**
 * One slim row under the write pill: the marks WhatsApp has (bold, italic, strike, monospace, the two lists), then the writer's
 * dictation (F3, stop, microphone, speech service and key) and spelling (Shift+F7), and what it is doing. Reading aloud is left out,
 * as fxterm does: F9 belongs to the WhatsApp app here.
 */
final class ComposeTools {

    static final Set<EditorAction> KEEP = EnumSet.of(BOLD, ITALIC, STRIKE, CODE, BULLETS, NUMBERS);

    private ComposeTools() {}

    static HBox of(MarkdownEditor md, Writer writer) {
        var omit = EnumSet.complementOf(EnumSet.copyOf(KEEP)).toArray(EditorAction[]::new);
        var marks = (Pane) md.toolbar(omit);
        while (!marks.getChildren().isEmpty() && marks.getChildren().getLast() instanceof Separator) marks.getChildren().removeLast();
        var bar = (Pane) writer.bar();
        var seps = new ArrayList<Integer>();
        for (var i = 0; i < bar.getChildren().size(); i++) if (bar.getChildren().get(i) instanceof Separator) seps.add(i);
        if (seps.size() >= 2) bar.getChildren().subList(seps.get(0), seps.get(1)).clear();
        HBox.setHgrow(bar, Priority.ALWAYS);
        var row = new HBox(0, marks, new Separator(Orientation.VERTICAL), bar);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("compose-tools");
        row.setMinWidth(0);
        row.setMaxWidth(Region.USE_PREF_SIZE);
        return row;
    }

    /** The writer's own dictate button (the first of its bar) goes through the app, as F3 does, so a missing key is explained. */
    static void guard(HBox row, Runnable dictate) {
        if (row.getChildren().getLast() instanceof Pane bar && !bar.getChildren().isEmpty() && bar.getChildren().getFirst() instanceof Button b)
            b.setOnAction(e -> dictate.run());
    }

    /** Dictation is on: the writer's stop button is enabled exactly then (it has no property of its own to watch). */
    static ObservableBooleanValue dictating(HBox row) {
        return row.lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && b.getTooltip() != null && "Stop dictation".equals(b.getTooltip().getText()))
                .findFirst().<ObservableBooleanValue>map(n -> n.disabledProperty().not()).orElseGet(() -> new SimpleBooleanProperty(false));
    }
}
