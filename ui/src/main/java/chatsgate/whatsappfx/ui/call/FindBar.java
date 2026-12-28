package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

/** F3: find words in the transcript. Typing lights every match; Enter or Down goes to the next, Up to the one before; Esc closes. */
final class FindBar {

    final TextField field = new TextField();
    final Label count = new Label();
    final HBox node;
    final TranscriptModel model;
    final StreamContext ctx;
    final StreamView view;
    final Runnable redraw;
    int total;

    FindBar(TranscriptModel model, StreamContext ctx, StreamView view, Runnable redraw, Runnable copy) {
        this.model = model;
        this.ctx = ctx;
        this.view = view;
        this.redraw = redraw;
        field.getStyleClass().add("fin");
        field.setPromptText("Find");
        field.textProperty().addListener((o, was, now) -> { ctx.current = 0; update(); });
        field.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        count.getStyleClass().add("find-count");
        var up = button("↑", () -> step(-1));
        var down = button("↓", () -> step(1));
        var grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        var copyButton = new HBox(5, Keys.cap("F8"), new Label("Copy"));
        Tips.on(copyButton, "Copy the transcript", "F8");
        copyButton.getStyleClass().add("tbtn");
        copyButton.setAlignment(Pos.CENTER);
        copyButton.setOnMouseClicked(e -> copy.run());
        var esc = button("✕", this::close);
        esc.setTooltip(Tips.of(Keys.tip("Close", "Esc")));
        up.setTooltip(Tips.of(Keys.tip("Earlier match", "Up")));
        down.setTooltip(Tips.of(Keys.tip("Next match", "Enter or Down")));
        node = new HBox(8, CallIcons.of("search", 16, Color.web("#aebac1"), "ink-3"), field, count, up, down, grow, copyButton, esc);
        node.getStyleClass().add("find");
        node.setAlignment(Pos.CENTER_LEFT);
        node.setVisible(false);
        node.setManaged(false);
    }

    static Label button(String s, Runnable r) {
        var l = new Label(s);
        l.getStyleClass().add("fb");
        l.setOnMouseClicked(e -> r.run());
        return l;
    }

    boolean open() { return node.isVisible(); }

    void show() {
        node.setVisible(true);
        node.setManaged(true);
        field.requestFocus();
        field.selectAll();
        update();
    }

    void close() {
        node.setVisible(false);
        node.setManaged(false);
        ctx.find = null;
        ctx.current = -1;
        redraw.run();
        view.pane.requestFocus();
    }

    void key(KeyEvent e) {
        switch (e.getCode()) {
            case ENTER, DOWN -> step(1);
            case UP -> step(-1);
            case ESCAPE -> close();
            default -> { return; }
        }
        e.consume();
    }

    void step(int d) {
        if (total == 0) return;
        ctx.current = Math.floorMod(ctx.current + d, total);
        update();
    }

    void update() {
        var q = field.getText();
        ctx.find = q;
        ctx.firstMatch.clear();
        total = 0;
        String at = null;
        for (var l : model.ordered()) {
            var n = BubbleText.count(l.shown(), q);
            if (n == 0) continue;
            ctx.firstMatch.put(l.id(), total);
            if (ctx.current >= total && ctx.current < total + n) at = l.id();
            total += n;
        }
        count.setText(q.isBlank() ? "" : total == 0 ? "no match" : (ctx.current + 1) + " of " + total);
        redraw.run();
        if (at != null && view.of(at) != null) view.follow.reveal(view.of(at).row);
    }
}
