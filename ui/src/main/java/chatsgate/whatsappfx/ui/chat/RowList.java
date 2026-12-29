package chatsgate.whatsappfx.ui.chat;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.HPos;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

import java.util.function.Function;

/**
 * The chat list and the conversation (PRP 002V). After xdsswar's core-list-view: where a row stands is reckoned, and only the rows on
 * screen exist. That one wants rows of one height and keeps a row for every item ever shown; here a height is measured once and
 * remembered ({@link Heights}) and the rows are used again ({@link Rows}). The view hangs on one row ({@link #top}) and how much of it
 * is cut off, so what comes in above, or changes its height, does not move what is being read.
 */
final class RowList<T> extends Region {

    /** As in JavaFX's list: a wheel line is a row, but at most this part of the height. */
    static final int LINES = 8;
    /** Wheel steps of fewer pixels go at once. */
    static final int SMALL = 8;

    final ObservableList<T> items;
    final Function<RowList<T>, Row<T>> factory;
    final Heights heights;
    final ScrollBar bar = new ScrollBar();
    private final Rows<T> rows = new Rows<>(this);
    final Glide glide = new Glide(this);
    private final Rectangle clip = new Rectangle();
    private int top;
    /** Where the row {@link #top} starts: 0 or less once laid out. */
    private double offset;
    private boolean moving;
    /** The list stands at its end, whatever comes in or grows, until it is moved ({@link EndHold}). */
    boolean stick;
    private Node placeholder;
    private int selected = -1;
    private final ReadOnlyObjectWrapper<T> selectedItem = new ReadOnlyObjectWrapper<>();

    /** {@code same}: every row is as high as the first. */
    RowList(ObservableList<T> items, boolean same, Function<RowList<T>, Row<T>> factory) {
        this.items = items;
        this.factory = factory;
        heights = new Heights(same);
        heights.insert(0, items.size());
        setAccessibleRole(AccessibleRole.LIST_VIEW);
        setClip(clip);
        bar.setOrientation(Orientation.VERTICAL);
        bar.setMax(1);
        bar.setVisible(false);
        bar.valueProperty().addListener((o, was, now) -> { if (!moving) toShare(now.doubleValue()); });
        bar.pressedProperty().addListener(o -> requestLayout()); // while it is held its place is the hand's, see stand
        getChildren().add(bar);
        items.addListener((ListChangeListener<T>) this::changed);
        addEventHandler(ScrollEvent.SCROLL, this::wheel);
        addEventHandler(MouseEvent.MOUSE_PRESSED, this::press);
    }

    void add(Row<T> r) { getChildren().addFirst(r); }

    void drop(Row<T> r) { getChildren().remove(r); }

    /** Shown while there are no items. */
    void placeholder(Node text) {
        placeholder = new javafx.scene.layout.StackPane(text);
        placeholder.getStyleClass().add("placeholder");
        getChildren().add(placeholder);
    }

    /** The first row on screen; far from the top when nothing is laid out yet. */
    int firstVisible() { return rows.live.isEmpty() ? Integer.MAX_VALUE : rows.live.getFirst().index; }

    /** The last row on screen; the last of all when nothing is laid out yet. */
    int lastVisible() { return rows.live.isEmpty() ? items.size() - 1 : rows.live.getLast().index; }

    /** Where the first row on screen starts: negative when its top is cut off. */
    double firstOffset() { return rows.live.isEmpty() ? 0 : rows.live.getFirst().getLayoutY(); }

    /** How far the last row on screen reaches under the lower edge. */
    double cut() { return rows.live.isEmpty() ? 0 : rows.live.getLast().getLayoutY() + rows.live.getLast().high - getHeight(); }

    /** The last row is whole above the lower edge; one taller than the view shows from its top. */
    boolean atEnd() {
        if (rows.live.isEmpty() || lastVisible() < items.size() - 1) return false;
        return cut() < 2 || rows.live.getLast().high > getHeight() && rows.live.getLast().getLayoutY() < 2;
    }

    /** Nothing more to see in this direction. */
    boolean standsAt(boolean end) {
        if (rows.live.isEmpty()) return true;
        return end ? lastVisible() >= items.size() - 1 && cut() < 0.5 : firstVisible() == 0 && firstOffset() >= 0;
    }

    /** Row {@code i} to the upper edge, or as near as the end allows. */
    void scrollTo(int i) { glide.end(); hang(Math.clamp(i, 0, Math.max(0, items.size() - 1)), 0); }

    void pixels(double down) { hang(top, offset - down); }

    void page(int direction) { glide.end(); pixels(direction * getHeight() * 0.85); }

    /** Row {@code row} so that it starts at {@code y}; a glide goes on from there. */
    void hang(int row, double y) {
        stick = false;
        top = row;
        offset = y;
        requestLayout();
    }

    /** Scrolls only as far as needed to show row {@code i} whole, unlike {@link #scrollTo}, which puts it at the top. */
    void reveal(int i) {
        if (i < 0 || i >= items.size()) return;
        glide.end();
        layout();
        if (rows.live.isEmpty() || i < firstVisible()) { scrollTo(i); return; }
        var r = rows.showing(i);
        var high = rows.high(i);
        if (r != null && r.getLayoutY() >= 0 && r.getLayoutY() + high <= getHeight()) return;
        if (r != null && r.getLayoutY() < 0 || high > getHeight()) scrollTo(i);
        else hang(i, getHeight() - high);
    }

    private void wheel(ScrollEvent e) {
        var line = Math.min(heights.average(), getHeight() / LINES);
        var by = switch (e.getTextDeltaYUnits()) {
            case PAGES -> e.getTextDeltaY() * getHeight();
            case LINES -> e.getTextDeltaY() * line;
            case NONE -> e.getDeltaY();
        };
        if (by == 0) return;
        // a touch pad sends small steps, or pixels with a glide of their own
        if (e.getTextDeltaYUnits() == ScrollEvent.VerticalTextScrollUnits.NONE || Math.abs(by) < SMALL) { glide.end(); pixels(-by); }
        else glide.push(-by);
        e.consume();
    }

    /** The bar was moved. */
    private void toShare(double share) {
        glide.end();
        // the heights are partly a guess: the end is the last row, wherever the guess puts it
        if (share >= 1) { scrollTo(items.size() - 1); return; }
        var y = share * Math.max(0, heights.total() - getHeight());
        var row = heights.at(y);
        hang(row, heights.before(row) - y);
    }

    ReadOnlyObjectProperty<T> selectedItemProperty() { return selectedItem.getReadOnlyProperty(); }

    T selected() { return selectedItem.get(); }

    int selectedIndex() { return selected; }

    void select(int i) {
        selected = i >= 0 && i < items.size() ? i : -1;
        for (var r : rows.live) r.select(r.index == selected);
        selectedItem.set(selected < 0 ? null : items.get(selected));
    }

    private void press(MouseEvent e) {
        glide.end();
        if (e.getButton() != MouseButton.PRIMARY && e.getButton() != MouseButton.SECONDARY) return;
        for (var n = e.getTarget() instanceof Node t ? t : null; n != null && n != this; n = n.getParent())
            if (n instanceof Row<?> r && r.getParent() == this) { select(r.index); return; }
    }

    /** Every row on screen is filled again. */
    void refresh() {
        for (var r : rows.live) r.stale = true;
        requestLayout();
    }

    /** The row that shows {@code item}, if one does, is filled again. */
    void refresh(T item) {
        for (var r : rows.live) if (r.getItem() == item) { r.stale = true; requestLayout(); }
    }

    private void changed(ListChangeListener.Change<? extends T> c) {
        var pick = selected;
        while (c.next()) {
            int from = c.getFrom(), to = c.getTo();
            if (c.wasPermutated() || c.wasUpdated()) {
                heights.forget(from, to);
                for (var r : rows.live) if (r.index >= from && r.index < to) r.stale = true;
                if (c.wasPermutated() && pick >= from && pick < to) pick = c.getPermutation(pick);
                continue;
            }
            // rows that replace others stand in their place; only the rest makes the list longer or shorter
            int kept = Math.min(c.getRemovedSize(), c.getAddedSize()), at = from + kept, gone = c.getRemovedSize() - kept, come = c.getAddedSize() - kept;
            heights.forget(from, at);
            heights.remove(at, gone);
            heights.insert(at, come);
            for (var r : rows.live) r.index = moved(r.index, at, gone, come);
            pick = moved(pick, at, gone, come);
            // new rows right above the uppermost one: seen when the list stands at the top, else out of sight
            if (gone > 0 || top != at || offset < 0) {
                var stays = moved(top, at, gone, come);
                if (stays < 0) offset = 0;
                top = stays < 0 ? at : stays;
            }
        }
        top = Math.clamp(top, 0, Math.max(0, items.size() - 1));
        rows.keep(0, items.size() - 1);
        select(pick);
        requestLayout();
    }

    /** Where row {@code i} is after {@code gone} rows left and {@code come} came at {@code at}; -1 when it left itself. */
    static int moved(int i, int at, int gone, int come) {
        return i < at ? i : i < at + gone ? -1 : i - gone + come;
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth(), h = getHeight();
        clip.setWidth(w);
        clip.setHeight(h);
        if (placeholder != null) {
            placeholder.setVisible(items.isEmpty());
            layoutInArea(placeholder, 0, 0, w, h, 0, HPos.CENTER, VPos.CENTER);
        }
        var none = items.isEmpty() || w <= 0 || h <= 0;
        if (none) { rows.keep(0, -1); bar.setVisible(false); }
        else {
            place(w - (bar.isVisible() ? thick() : 0), h);
            var need = heights.total() > h + 0.5;
            if (need != bar.isVisible()) { bar.setVisible(need); place(w - (need ? thick() : 0), h); }
        }
        rows.trim();
        if (!none) stand(w, h);
    }

    private double thick() { return snapSizeX(bar.prefWidth(-1)); }

    /** Which rows are on screen: reckoned from the heights, measuring only those never measured. */
    private void place(double width, double h) {
        rows.width = width;
        heights.width(width);
        if (stick) { top = items.size() - 1; offset = 0; }
        rows.keep(near(0), near(h));
        for (var r : java.util.List.copyOf(rows.live)) rows.at(r.index);
        up();
        while (top < items.size() - 1 && offset + rows.high(top) <= 0) offset += rows.high(top++);
        var last = top;
        var y = offset;
        while ((y += rows.high(last)) < h && last < items.size() - 1) last++;
        if (y < h) { offset += h - y; up(); }
        y = offset;
        for (last = top; last < items.size() && y < h; last++) y += rows.at(last).high;
        rows.keep(top, last - 1);
    }

    /** Rows above as far as there is room over the uppermost. */
    private void up() {
        while (offset > 0 && top > 0) offset -= rows.high(--top);
        offset = Math.min(offset, 0);
    }

    /** About which row is at {@code y} of the view, before anything is measured. */
    private int near(double y) {
        var i = top;
        var at = offset;
        while (at > y && i > 0) at -= heights.or(--i);
        while (at + heights.or(i) < y && i < items.size() - 1) at += heights.or(i++);
        return i;
    }

    private void stand(double w, double h) {
        var y = offset;
        for (var r : rows.live) {
            var from = snapPositionY(y);
            y += r.high;
            r.resizeRelocate(0, from, rows.width, snapPositionY(y) - from);
        }
        if (!bar.isVisible()) return;
        var total = heights.total();
        moving = true;
        bar.setVisibleAmount(h / total);
        bar.setBlockIncrement(h / total);
        bar.setUnitIncrement(heights.average() / total);
        if (!bar.isPressed()) bar.setValue(Math.clamp((heights.before(top) - offset) / Math.max(1, total - h), 0, 1));
        moving = false;
        bar.resizeRelocate(w - thick(), 0, thick(), h);
    }

    @Override protected double computePrefHeight(double width) { return 400; }

    @Override protected double computePrefWidth(double height) { return 248; }

    @Override protected double computeMinHeight(double width) { return 0; }

    @Override protected double computeMinWidth(double height) { return 0; }
}
