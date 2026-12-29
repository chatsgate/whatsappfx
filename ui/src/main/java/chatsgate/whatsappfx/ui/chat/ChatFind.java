package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.daemon.Queries;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import module java.base;

/**
 * Search inside the open chat (PRP 0027): the bar under the header, opened by the header's glass or Shift+F2. Typing looks in the
 * whole index of this chat (not only the messages loaded), newest match first; Enter or Down goes to the next older match, Up to the
 * newer one, Esc closes. The match is brought on screen (older pages are loaded when it is not among the loaded messages) and its
 * bubble is outlined. FX thread, except the lookup.
 */
final class ChatFind {

    static final int MAX = 500;
    static final String KEY = "Shift+F2";
    /** Typing waits this long before looking: one look per pause, not one scan of the chat per key (PRP 002A). */
    static final javafx.util.Duration PAUSE = javafx.util.Duration.millis(300);

    final MessagePane pane;
    final TextField field = new TextField();
    final Label count = new Label();
    final HBox node;
    /** Matches of the current text, newest first: id and time. */
    private List<long[]> times = List.of();
    private List<String> ids = List.of();
    private int at;
    /** Counts the lookups asked for; one that a newer one replaced is dropped, before its scan or after it. */
    private volatile long ask;
    private final javafx.animation.PauseTransition typing = new javafx.animation.PauseTransition(PAUSE);
    /** The id of the message now shown as found, or null. */
    String current;
    private boolean jumped;

    ChatFind(MessagePane pane) {
        this.pane = pane;
        field.getStyleClass().add("fin");
        field.setPromptText("Search in this chat");
        typing.setOnFinished(e -> look());
        field.textProperty().addListener((o, was, now) -> { ask++; typing.playFromStart(); });
        field.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        count.getStyleClass().add("find-count");
        var up = button("↑", () -> step(-1));
        up.setTooltip(Tips.of("Newer match (Up)"));
        var down = button("↓", () -> step(1));
        down.setTooltip(Tips.of("Older match (Enter or Down)"));
        var grow = new Region();
        HBox.setHgrow(field, Priority.ALWAYS);
        var esc = button("✕", this::close);
        esc.setTooltip(Tips.of(chatsgate.whatsappfx.ui.Keys.tip("Close", "Esc")));
        node = new HBox(8, Icons.of("search", 16, "ink-muted"), field, count, down, up, grow, esc);
        node.getStyleClass().add("find");
        node.setAlignment(Pos.CENTER_LEFT);
        node.setPadding(new Insets(6, 16, 6, 16));
        node.setVisible(false);
        node.setManaged(false);
    }

    private static Label button(String s, Runnable r) {
        var l = new Label(s);
        l.getStyleClass().add("fb");
        l.setCursor(javafx.scene.Cursor.HAND);
        l.setOnMouseClicked(e -> r.run());
        return l;
    }

    boolean open() { return node.isVisible(); }

    /** A message that is a match and the current one: its bubble is outlined. */
    boolean found(Msg m) {
        if (current == null || m == null) return false;
        if (current.equals(m.id())) return true;
        for (var a : Albums.members(m)) if (current.equals(a.id())) return true;
        return false;
    }

    void show() {
        node.setVisible(true);
        node.setManaged(true);
        field.requestFocus();
        field.selectAll();
        look();
    }

    /** Closes the bar; when a far match was shown, the newest messages are loaded again. */
    void close() {
        if (!open()) return;
        node.setVisible(false);
        node.setManaged(false);
        typing.stop();
        ask++;
        times = List.of();
        ids = List.of();
        current = null;
        count.setText("");
        pane.view.refresh();
        if (jumped && pane.jid != null) pane.load(pane.jid);
        jumped = false;
        pane.compose.focus();
    }

    /** Another chat was opened: the bar goes without reloading anything. */
    void reset() {
        jumped = false;
        close();
        field.clear();
    }

    /** True while an older page shown for a match replaces the newest ones: new messages are not merged in until Esc. */
    boolean away() { return jumped; }

    private void key(KeyEvent e) {
        switch (e.getCode()) {
            // typed and Enter at once: look for what is typed now, not step through the matches of the text before it
            case ENTER, DOWN -> { if (typing.getStatus() == javafx.animation.Animation.Status.RUNNING) { typing.stop(); look(); } else step(1); }
            case UP -> step(-1);
            case ESCAPE -> close();
            default -> { return; }
        }
        e.consume();
    }

    private void look() {
        var q = field.getText().strip();
        var jid = pane.jid;
        var mine = ++ask;
        if (q.isEmpty() || jid == null) {
            times = List.of();
            ids = List.of();
            current = null;
            count.setText("");
            pane.view.refresh();
            return;
        }
        pane.data.io.submit(() -> {
            if (mine != ask) return; // more was typed while this waited its turn
            var rows = Queries.messages(pane.data.hub.index.db(), pane.data.hub.account, jid, q, null, MAX);
            var tt = new ArrayList<long[]>();
            var ii = new ArrayList<String>();
            for (var r : rows) {
                var id = ChatData.str(r.get("id"));
                if (id == null) continue;
                tt.add(new long[]{ChatData.num(r.get("ts"))});
                ii.add(id);
            }
            Platform.runLater(() -> {
                if (mine != ask || !pane.shows(jid)) return;
                times = tt;
                ids = ii;
                at = 0;
                go();
            });
        });
    }

    void step(int d) {
        if (ids.isEmpty()) return;
        at = Math.floorMod(at + d, ids.size());
        go();
    }

    private void go() {
        if (ids.isEmpty()) {
            current = null;
            count.setText(field.getText().isBlank() ? "" : "no match");
            pane.view.refresh();
            return;
        }
        var id = ids.get(at);
        count.setText((at + 1) + " of " + ids.size() + (ids.size() >= MAX ? "+" : ""));
        var row = Albums.rowOf(pane.items, id);
        if (row >= 0) { show(id, row); return; }
        // not loaded: the page that ends at this message replaces what is shown; Esc brings the newest back
        var jid = pane.jid;
        var ts = times.get(at)[0];
        var mine = ask;
        pane.data.io.submit(() -> {
            var page = pane.data.messages(jid, ts + 1);
            Platform.runLater(() -> {
                if (mine != ask || !pane.shows(jid)) return;
                jumped = true;
                pane.items.setAll(Times.layout(page));
                var r = Albums.rowOf(pane.items, id);
                show(id, Math.max(0, r));
            });
        });
    }

    private void show(String id, int row) {
        current = id;
        pane.end.look();
        pane.view.scrollTo(Math.max(0, row - 2));
        Platform.runLater(() -> pane.view.scrollTo(Math.max(0, row - 2)));
        pane.view.refresh();
    }
}
