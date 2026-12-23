package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Path;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.lang.ref.WeakReference;

import module java.base;

/**
 * Part of one message's words selected with the mouse and copied (PRP 0025): press where the selection starts, drag to where it
 * ends, Ctrl+C (Cmd+C) or "Copy selection" in the menu copies it. It runs over all the lines of the message (items, quotes, code),
 * is drawn as a tint behind the words, goes with the next press anywhere in the list or when the cell shows another message, and
 * does nothing while messages are ticked to forward. A link or a number still opens on a plain click: only a drag selects.
 */
final class TextSelect {

    static final Color TINT = Color.rgb(51, 144, 255, 0.35);
    /** Marks the nodes that are room only (the time's corner, the direction marks): counted by the flow, never copied. */
    static final String ROOM = "wa-room";
    static final String MARKER = "wa-marker";

    final MessageBody body;
    final Group paint = new Group();
    final Supplier<Boolean> ticking;
    /** The one selection on screen: its message holds it, not this, or the last one made would keep its closed window (PRP 001H). */
    static WeakReference<TextSelect> last = new WeakReference<>(null);
    /** The message it belongs to. */
    Msg msg;
    /** Anchor and focus: a line of the body and a place in it. */
    int aLine, aAt, fLine, fAt;
    boolean has, dragging, moved;

    TextSelect(MessageBody body, Supplier<Boolean> ticking) {
        this.body = body;
        this.ticking = ticking;
        paint.setMouseTransparent(true);
        paint.setManaged(false);
        paint.setAutoSizeChildren(false);
        body.setCursor(Cursor.TEXT);
        body.addEventHandler(MouseEvent.MOUSE_PRESSED, this::press);
        body.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::drag);
        body.addEventHandler(MouseEvent.MOUSE_RELEASED, this::release);
        // the click that ends a drag opens no link
        body.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> { if (moved) { e.consume(); moved = false; } });
    }

    /** The flows of the body that hold words, top to bottom. */
    List<TextFlow> flows() {
        var out = new ArrayList<TextFlow>();
        collect(body, out);
        return out;
    }

    private static void collect(Node n, List<TextFlow> out) {
        if (n instanceof TextFlow f) { if (!f.getStyleClass().contains(MARKER)) out.add(f); return; }
        if (n instanceof javafx.scene.Parent p) p.getChildrenUnmodifiable().forEach(c -> collect(c, out));
    }

    static List<Slice.Piece> pieces(TextFlow f) {
        var out = new ArrayList<Slice.Piece>();
        for (var n : f.getChildren()) {
            if (n instanceof Text t) out.add(t.getProperties().containsKey(ROOM) ? Slice.Piece.room(t.getText()) : Slice.Piece.words(t.getText()));
            else if (n instanceof Label l) out.add(Slice.Piece.unit(l.getText()));
            else out.add(Slice.Piece.unit(""));
        }
        return out;
    }

    /** The line and place under a point of the scene: the nearest line when the point is above, between or below them. */
    int[] at(List<TextFlow> flows, double sx, double sy) {
        var best = 0;
        var gap = Double.MAX_VALUE;
        for (var i = 0; i < flows.size(); i++) {
            var b = flows.get(i).localToScene(flows.get(i).getBoundsInLocal());
            var d = sy < b.getMinY() ? b.getMinY() - sy : sy > b.getMaxY() ? sy - b.getMaxY() : 0;
            if (d < gap) { gap = d; best = i; }
        }
        var f = flows.get(best);
        var p = f.sceneToLocal(sx, sy);
        var end = Slice.end(pieces(f));
        var at = gap > 0 && sy < f.localToScene(f.getBoundsInLocal()).getMinY() ? 0
                : gap > 0 ? end : Math.clamp(f.hitTest(new Point2D(p.getX(), p.getY())).getInsertionIndex(), 0, end);
        return new int[] {best, at};
    }

    void press(MouseEvent e) {
        moved = false;
        if (e.getButton() != MouseButton.PRIMARY || ticking.get()) return;
        var flows = flows();
        if (flows.isEmpty()) return;
        var p = at(flows, e.getSceneX(), e.getSceneY());
        aLine = fLine = p[0];
        aAt = fAt = p[1];
        dragging = true;
        has = false;
        last = new WeakReference<>(this);
        redraw();
    }

    void drag(MouseEvent e) {
        if (!dragging) return;
        var flows = flows();
        if (flows.isEmpty()) return;
        var p = at(flows, e.getSceneX(), e.getSceneY());
        fLine = p[0];
        fAt = p[1];
        has = aLine != fLine || aAt != fAt;
        if (has) moved = true;
        redraw();
    }

    void release(MouseEvent e) {
        dragging = false;
        if (!has) clear();
    }

    boolean any() {
        return has && !text().isEmpty();
    }

    /** The selected words, as they read. */
    String text() {
        if (!has) return "";
        var lines = flows().stream().map(TextSelect::pieces).toList();
        if (lines.isEmpty() || Math.max(aLine, fLine) >= lines.size()) return "";
        return Slice.of(lines, aLine, aAt, fLine, fAt);
    }

    void copy() {
        var s = text();
        if (!s.isEmpty()) MessageMenu.copy(s);
    }

    /** The selection on screen, or null. */
    static TextSelect active() { return last.get(); }

    static void clearActive() {
        var active = active();
        if (active != null) active.clear();
        last.clear();
    }

    /** Ctrl+C (Cmd+C) in the list: true when a selection took it. */
    static boolean copyKey(javafx.scene.input.KeyEvent e) {
        if (!e.isShortcutDown() || e.isAltDown() || e.isShiftDown() || e.getCode() != javafx.scene.input.KeyCode.C) return false;
        var active = active();
        if (active == null || !active.any()) return false;
        active.copy();
        return true;
    }

    void clear() {
        if (!has && paint.getChildren().isEmpty()) return;
        has = false;
        dragging = false;
        moved = false;
        paint.getChildren().clear();
    }

    /** The tint behind the selected places: one shape per line. */
    void redraw() {
        paint.getChildren().clear();
        if (!has) return;
        var flows = flows();
        var lo = aLine < fLine || aLine == fLine && aAt <= fAt;
        var l0 = lo ? aLine : fLine;
        var p0 = lo ? aAt : fAt;
        var l1 = lo ? fLine : aLine;
        var p1 = lo ? fAt : aAt;
        for (var i = l0; i <= l1 && i < flows.size(); i++) {
            var f = flows.get(i);
            var end = Slice.end(pieces(f));
            var from = i == l0 ? p0 : 0;
            var to = i == l1 ? p1 : end;
            if (to <= from) continue;
            var shape = new Path(f.rangeShape(from, Math.min(to, end)));
            shape.setFill(TINT);
            shape.setStroke(null);
            shape.setMouseTransparent(true);
            var at = paint.sceneToLocal(f.localToScene(0, 0));
            shape.setLayoutX(at.getX());
            shape.setLayoutY(at.getY());
            paint.getChildren().add(shape);
        }
    }

    /** Where the tint goes: first in the pane that holds the body, so it lies behind the words. */
    void into(Pane pane) {
        pane.getChildren().addFirst(paint);
    }
}
