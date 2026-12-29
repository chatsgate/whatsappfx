package chatsgate.whatsappfx.ui.chat;

import java.util.ArrayList;
import java.util.List;

/**
 * The rows a {@link RowList} has made: those on screen, and up to {@link #SPARE} kept for the next ones. A row that leaves the screen
 * is filled with the next item; none is kept for an item that is not on screen.
 */
final class Rows<T> {

    static final int SPARE = 5;

    final RowList<T> list;
    /** On screen, by index. */
    final List<Row<T>> live = new ArrayList<>();
    final List<Row<T>> free = new ArrayList<>();
    double width;

    Rows(RowList<T> list) { this.list = list; }

    Row<T> showing(int i) {
        for (var r : live) if (r.index == i) return r;
        return null;
    }

    double high(int i) {
        var known = list.heights.get(i);
        return known > 0 ? known : at(i).high;
    }

    /** The row for item {@code i}, filled and measured. */
    Row<T> at(int i) {
        var r = showing(i);
        if (r == null) live.add(r = unused(i));
        var item = list.items.get(i);
        var fresh = r.stale || r.getItem() != item;
        if (fresh) {
            r.stale = false;
            r.setVisible(true);
            r.fill(item);
            r.select(i == list.selectedIndex());
            r.applyCss();
        }
        measure(r, fresh);
        return r;
    }

    /** Measured only when its content or the width changed: a picture that comes in marks its row as needing a layout. */
    private void measure(Row<T> r, boolean fresh) {
        var known = list.heights.same || !fresh && !r.isNeedsLayout() ? list.heights.get(r.index) : 0;
        r.high = known > 0 ? known : Math.max(1, list.snapSizeY(r.prefHeight(width)));
        list.heights.set(r.index, r.high);
    }

    private Row<T> unused(int i) {
        // one that just left with this very item needs nothing: the list is often hung on another row and shows the same ones
        for (var f : free) if (f.getItem() == list.items.get(i)) { free.remove(f); f.index = i; return f; }
        Row<T> r;
        if (free.isEmpty()) {
            r = list.factory.apply(list);
            r.list = list;
            list.add(r);
        } else r = free.removeLast();
        r.index = i;
        r.stale = true;
        return r;
    }

    /** Only the rows from {@code from} to {@code to} stay on screen. */
    void keep(int from, int to) {
        for (var it = live.iterator(); it.hasNext(); ) {
            var r = it.next();
            if (r.index >= from && r.index <= to) continue;
            it.remove();
            r.index = -1;
            free.add(r);
        }
    }

    /** After a layout: what is not on screen shows nothing, and all but a few go. */
    void trim() {
        live.sort((a, b) -> Integer.compare(a.index, b.index));
        while (free.size() > SPARE) list.drop(free.removeFirst());
        for (var r : free) if (r.getItem() != null) {
            r.setVisible(false);
            r.select(false);
            r.fill(null);
        }
    }
}
