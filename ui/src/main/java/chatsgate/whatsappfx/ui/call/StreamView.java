package chatsgate.whatsappfx.ui.call;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.*;

import module java.base;

/**
 * The transcript as one stream (layout B): Asha on the left, Me on the right, in the order spoken, brackets round what was said at
 * once. Nodes are made once per line and changed in place; the list of top-level pieces is set again only when it changed.
 */
final class StreamView {

    final VBox content = new VBox(6);
    final ScrollPane pane = new ScrollPane(content);
    final Follow follow = new Follow(pane, content);
    final Map<String, Bubble> bubbles = new HashMap<>();
    final Map<String, VBox> brackets = new HashMap<>();
    final Map<String, HBox> extras = new HashMap<>();
    final List<Node> order = new ArrayList<>();
    StreamLayout layout;
    BiConsumer<String, Integer> clicks;
    int lineCount;

    StreamView() {
        content.getStyleClass().add("stream");
        pane.getStyleClass().add("stream-pane");
        pane.setFitToWidth(true);
        pane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pane.setFocusTraversable(false);
    }

    void render(TranscriptModel m, StreamContext ctx) {
        layout = StreamLayout.of(m.lines.values(), m.notes, ctx.now);
        var kids = new ArrayList<Node>();
        var used = new HashSet<String>();
        Boolean prevMe = null;
        for (var b : layout.blocks) {
            switch (b) {
                case One o -> {
                    var l = o.line();
                    kids.add(bubble(l, ctx, prevMe == null || prevMe != l.me()));
                    if (!l.echo()) prevMe = l.me();
                }
                case Bracket g -> { kids.add(bracket(g, ctx, used)); prevMe = null; }
                case Chip c -> kids.add(chip(c.line(), ctx));
                case Note n -> { kids.add(note(n)); prevMe = null; }
            }
        }
        brackets.keySet().retainAll(used);
        var lines = m.lines.size();
        var fresh = lines - lineCount;
        lineCount = lines;
        follow.change(() -> { if (!kids.equals(order)) { order.clear(); order.addAll(kids); content.getChildren().setAll(kids); } }, fresh);
    }

    Node bubble(CallLine l, StreamContext ctx, boolean withAvatar) {
        var b = bubbles.computeIfAbsent(l.id(), id -> clickable(new Bubble(l, ctx)));
        b.show(l, ctx, layout.cuts.getOrDefault(l.id(), List.of()), withAvatar);
        return b.row;
    }

    /** A click on a word of a bubble: the window may open it for correcting, with that word chosen. */
    Bubble clickable(Bubble b) {
        b.box.setOnMouseClicked(e -> {
            if (clicks != null) clicks.accept(b.line.id(), b.text.wordAt(b.text.flow.sceneToLocal(e.getSceneX(), e.getSceneY())));
        });
        return b;
    }

    Node bracket(Bracket g, StreamContext ctx, Set<String> used) {
        used.add(g.key());
        var box = brackets.computeIfAbsent(g.key(), k -> {
            var v = new VBox(6, new Label());
            v.getStyleClass().add("bracket");
            v.getChildren().getFirst().getStyleClass().add("bracket-label");
            return v;
        });
        ((Label) box.getChildren().getFirst()).setText(g.label(ctx::hms, ctx.now));
        Bubble.toggle(box.getStyleClass(), "bracket-live", g.live());
        var rows = new ArrayList<Node>(List.of(box.getChildren().getFirst()));
        for (var l : g.lines()) rows.add(bubble(l, ctx, true));
        if (!rows.equals(box.getChildren())) box.getChildren().setAll(rows);
        return box;
    }

    Node chip(CallLine l, StreamContext ctx) {
        var row = extras.computeIfAbsent(l.id(), id -> {
            var t = new Label();
            t.getStyleClass().add("ichip-time");
            var w = new Label();
            w.getStyleClass().add("ichip-words");
            var c = new HBox(6, t, w);
            c.getStyleClass().add("ichip");
            c.setMaxWidth(Region.USE_PREF_SIZE);
            var r = new HBox(c);
            r.setAlignment(l.me() ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            r.setPadding(new javafx.geometry.Insets(0, l.me() ? 32 : 0, 0, l.me() ? 0 : 32));
            return r;
        });
        var c = (HBox) row.getChildren().getFirst();
        ((Label) c.getChildren().get(0)).setText(ctx.hms(l.start()));
        ((Label) c.getChildren().get(1)).setText(l.speaker() + ": " + l.shown());
        return row;
    }

    Node note(Note n) {
        return extras.computeIfAbsent(n.id(), id -> {
            var t = new Label(n.text());
            t.getStyleClass().addAll("note", n.warn() ? "note-warn" : "note-plain");
            t.setWrapText(true);
            var r = new HBox(t);
            r.setAlignment(Pos.CENTER);
            return r;
        });
    }

    /** The bubble row of a line, for selecting and scrolling to it. */
    Bubble of(String id) { return bubbles.get(id); }
}
