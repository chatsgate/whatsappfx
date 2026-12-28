package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import module java.base;

/**
 * Correcting a few words by hand, when the setting allows it: F7 turns it on, Up and Down choose a line (a blue frame), Enter or a
 * click on a word opens the line with that word selected, Tab selects the next word, Enter saves, Esc cancels, U takes the last
 * correction back. Live lines keep arriving meanwhile. The machine's text is kept; only the shown text changes.
 */
final class EditMode {

    final boolean allowed;
    final TranscriptModel model;
    final StreamView view;
    final StreamContext ctx;
    final Runnable redraw;
    final Consumer<String> saved;
    final HBox strip = new HBox(10);
    final Label key = Keys.cap("F7"), word = new Label("Editing"), help = new Label("Up / Down choose a line  ·  Enter edit  ·  Esc leave");
    boolean on;
    String editing;
    TextArea field;

    EditMode(boolean allowed, TranscriptModel model, StreamView view, StreamContext ctx, Runnable redraw, Consumer<String> saved) {
        this.allowed = allowed;
        this.model = model;
        this.view = view;
        this.ctx = ctx;
        this.redraw = redraw;
        this.saved = saved;
        var button = new HBox(6, key, word);
        button.getStyleClass().add("tbtn");
        button.setAlignment(Pos.CENTER);
        button.setOnMouseClicked(e -> toggle());
        help.getStyleClass().addAll("tool-help", "key-hint");
        Keys.show(help);
        strip.getChildren().addAll(button, help);
        strip.getStyleClass().add("tool");
        strip.setAlignment(Pos.CENTER_LEFT);
        strip.setVisible(false);
        strip.setManaged(false);
    }

    void toggle() {
        if (!allowed) return;
        if (on) leave();
        else {
            on = true;
            var lines = model.settled();
            if (ctx.selected == null && !lines.isEmpty()) ctx.selected = lines.getLast().id();
            show();
        }
    }

    void leave() {
        cancel();
        on = false;
        ctx.selected = null;
        show();
    }

    void show() {
        strip.setVisible(on);
        strip.setManaged(on);
        redraw.run();
        if (on && ctx.selected != null && view.of(ctx.selected) != null) view.follow.reveal(view.of(ctx.selected).row);
    }

    /** Up (-1) or Down (+1) to the next line that can be corrected. */
    void move(int d) {
        if (!on || editing != null) return;
        var lines = model.settled();
        if (lines.isEmpty()) return;
        var ids = lines.stream().map(CallLine::id).toList();
        var at = ids.indexOf(ctx.selected);
        ctx.selected = ids.get(Math.clamp(at < 0 ? ids.size() - 1 : at + d, 0, ids.size() - 1));
        show();
    }

    /** Opens a line for correcting with its {@code word}-th word selected (-1: the first). */
    void open(String id, int word) {
        if (!allowed) return;
        var l = model.lines.get(id);
        var b = view.of(id);
        if (l == null || b == null || l.partial() || l.echo()) return;
        if (!on) on = true;
        cancel();
        ctx.selected = id;
        show();
        editing = id;
        field = new TextArea(l.shown());
        field.setWrapText(true);
        field.setPrefRowCount(Math.clamp(l.shown().length() / 30 + 2, 2, 6));
        field.getStyleClass().add("edfield");
        field.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        var save = new Label("Enter  Save");
        save.getStyleClass().addAll("edbtn", "edbtn-save");
        save.setOnMouseClicked(e -> save());
        var cancel = new Label("Esc  Cancel");
        cancel.getStyleClass().add("edbtn");
        cancel.setOnMouseClicked(e -> cancel());
        var buttons = new HBox(8, save, cancel);
        b.box.getChildren().setAll(b.head, new VBox(6, field, buttons));
        field.requestFocus();
        select(Math.max(0, word));
    }

    void key(KeyEvent e) {
        if (e.getCode() == KeyCode.ENTER) { save(); e.consume(); }
        else if (e.getCode() == KeyCode.ESCAPE) { cancel(); e.consume(); }
        else if (e.getCode() == KeyCode.TAB) { select(wordAtCaret() + 1); e.consume(); }
    }

    void select(int k) {
        var text = field.getText();
        var at = 0;
        var i = 0;
        for (var w : Words.of(text)) {
            at = text.indexOf(w, at);
            if (i++ == k % Math.max(1, Words.of(text).size())) { field.selectRange(at, at + w.length()); return; }
            at += w.length();
        }
    }

    int wordAtCaret() {
        var c = Math.min(field.getSelection().getStart(), field.getLength());
        return Words.of(field.getText().substring(0, c) + "x").size() - 1;
    }

    void save() {
        if (editing == null) return;
        var id = editing;
        var text = field.getText().replace('\n', ' ');
        close();
        model.correct(id, text);
        redraw.run();
        saved.accept(id);
    }

    void cancel() {
        if (editing == null) return;
        close();
        redraw.run();
    }

    void close() {
        var b = view.of(editing);
        editing = null;
        field = null;
        if (b != null) b.box.getChildren().setAll(b.head, b.text.flow, b.heard);
    }
}
