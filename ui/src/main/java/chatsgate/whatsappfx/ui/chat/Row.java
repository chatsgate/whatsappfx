package chatsgate.whatsappfx.ui.chat;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.layout.Region;

/** One row of a {@link RowList}: what a ListCell is to a ListView, without a skin, a text and listeners of its own (PRP 002V). */
abstract class Row<T> extends Region {

    private static final PseudoClass FILLED = PseudoClass.getPseudoClass("filled"), SELECTED = PseudoClass.getPseudoClass("selected");

    RowList<T> list;
    int index = -1;
    double high;
    /** To be filled (again) before it is measured. */
    boolean stale = true;
    private T item;
    private Node graphic;
    private final ReadOnlyBooleanWrapper selected = new ReadOnlyBooleanWrapper();

    Row() {
        getStyleClass().add("list-cell");
        setAccessibleRole(AccessibleRole.LIST_ITEM);
    }

    final T getItem() { return item; }

    final boolean isSelected() { return selected.get(); }

    final ReadOnlyBooleanProperty selectedProperty() { return selected.getReadOnlyProperty(); }

    /** Shows this item; null: nothing. */
    abstract void show(T item);

    final void fill(T now) {
        item = now;
        pseudoClassStateChanged(FILLED, now != null);
        show(now);
    }

    final void select(boolean on) {
        if (on == selected.get()) return;
        pseudoClassStateChanged(SELECTED, on);
        selected.set(on);
    }

    final void setGraphic(Node n) {
        if (n == graphic) return;
        graphic = n;
        if (n == null) getChildren().clear();
        else getChildren().setAll(n);
    }

    @Override protected double computePrefHeight(double width) {
        var in = getInsets();
        return in.getTop() + in.getBottom() + (graphic == null ? 0 : graphic.prefHeight(width < 0 ? -1 : width - in.getLeft() - in.getRight()));
    }

    @Override public javafx.geometry.Orientation getContentBias() { return javafx.geometry.Orientation.HORIZONTAL; }

    @Override protected void layoutChildren() {
        if (graphic == null) return;
        var in = getInsets();
        graphic.resizeRelocate(in.getLeft(), in.getTop(), getWidth() - in.getLeft() - in.getRight(), getHeight() - in.getTop() - in.getBottom());
    }
}
