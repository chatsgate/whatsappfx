package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import module java.base;

/**
 * Ticking messages to forward (PRP 001A), from the menu's Forward… or Space on the cursor ({@link MsgKeys}). Space or a click
 * ticks and unticks, a tick sits left of each message, a ticked one lies on a band of the accent, and a bar takes the write box's
 * place: how many are ticked, Forward (Enter) and Cancel (Esc). A call or a deleted message cannot be ticked.
 */
final class Selection {

    /** The cell's side margin (MessageCell), and the room the tick takes of it on the left. */
    static final double MARGIN = 52, TICK = 26;

    final MessagePane pane;
    final Set<String> ticked = new LinkedHashSet<>();
    /** Bumped on every change, so the cells on screen repaint their tick without being rebuilt. */
    final SimpleIntegerProperty version = new SimpleIntegerProperty();
    /**
     * The list's cells, held only as long as the list itself holds them. A cell the list threw away would stay,
     * with a listener of its own on the pane, until the window closed (PRP 002R).
     */
    private final Set<MessageCell> cells = Collections.newSetFromMap(new WeakHashMap<>());
    final Label count = new Label();
    final VBox bar;
    final MsgKeys keys;
    boolean on;

    Selection(MessagePane pane) {
        this.pane = pane;
        var cancel = FwdIcons.button(FwdIcons.CLOSE, "Cancel (Esc)");
        cancel.setOnMouseClicked(e -> cancel());
        count.getStyleClass().add("select-count");
        var hint = new Label("Space or a click ticks, arrows move");
        hint.getStyleClass().addAll("select-hint", "key-hint");
        Keys.show(hint);
        hint.setMinWidth(0);
        var grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        var pill = new HBox(10, cancel, FwdIcons.key("Esc"), count, grow, hint, FwdIcons.go(FwdIcons.FORWARD, "Forward", "Enter", this::forward));
        pill.setAlignment(Pos.CENTER_LEFT);
        pill.getStyleClass().addAll("write-pill", "select-bar");
        bar = new VBox(pill);
        bar.setPadding(new Insets(8, 16, 12, 16));
        show(bar, false);
        keys = new MsgKeys(this);
        version.addListener(o -> repaint());
        pane.view.focusedProperty().addListener(o -> repaint());
    }

    /** Those that show a message; an empty one is painted when it gets one. */
    private void repaint() {
        for (var c : List.copyOf(cells)) if (c.getItem() != null) paint(c);
    }

    static CheckBox tick() {
        var t = new CheckBox();
        t.getStyleClass().add("msg-tick");
        t.setMouseTransparent(true);
        t.setFocusTraversable(false);
        t.setMinWidth(Region.USE_PREF_SIZE);
        show(t, false);
        return t;
    }

    /** The message row with room for its tick at the left. */
    static HBox row(CheckBox tick, HBox line) {
        HBox.setHgrow(line, Priority.ALWAYS);
        HBox.setMargin(tick, new Insets(0, 8, 0, 0));
        var r = new HBox(tick, line);
        r.setAlignment(Pos.CENTER_LEFT);
        return r;
    }

    /** A cell's part: a click ticks while ticking (and opens nothing), no menu while ticking, repaint on every change. */
    void attach(MessageCell c) {
        c.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> { if (on && e.getButton() == MouseButton.PRIMARY) { toggle(c.getItem()); e.consume(); } });
        c.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> { if (on) e.consume(); });
        c.selectedProperty().addListener(o -> paint(c));
        cells.add(c);
    }

    /**
     * The tick, the band of a ticked message and the cursor (a lighter band with a stripe in the accent at the left). The band spans
     * the list's width but not the day chip above, so the side margins move from the cell onto the message's row; the tick sits in
     * the left margin, so the bubbles stay where they were.
     */
    void paint(MessageCell c) {
        var m = c.getItem();
        var canTick = on && m != null && m.actionable();
        var isTicked = canTick && Albums.members(m).stream().anyMatch(x -> ticked.contains(x.id()));
        show(c.tick, on && m != null);
        c.tick.setDisable(!canTick);
        c.tick.setSelected(isTicked);
        var cursor = c.isSelected() && pane.view.isFocused() && m != null;
        var p = c.root.getPadding();
        c.root.setPadding(new Insets(p.getTop(), 0, p.getBottom(), 0));
        var row = (Region) c.tick.getParent();
        row.setPadding(new Insets(0, MARGIN, 0, (on ? MARGIN - TICK : MARGIN) - (cursor ? 3 : 0)));
        var band = isTicked ? 0.20 : cursor ? 0.09 : 0;
        row.setStyle((band == 0 ? "" : "-fx-background-color: " + tint(band) + ";") + (cursor ? " -fx-border-color: " + tint(1) + "; -fx-border-width: 0 0 0 3;" : ""));
    }

    /** The number's accent with some transparency, which a looked-up colour of the stylesheet cannot carry. */
    String tint(double alpha) {
        var c = Color.web(Theme.role(pane.data.hub.colour(), "acc"));
        return String.format(Locale.ROOT, "rgba(%d,%d,%d,%.2f)", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255), Math.round(c.getBlue() * 255), alpha);
    }

    /** Ticking starts, with {@code first} ticked (from the menu, or Space on the cursor). */
    void start(Msg first) {
        on = true;
        ticked.clear();
        if (first != null && first.actionable()) Albums.members(first).forEach(x -> ticked.add(x.id()));
        if (pane.emoji.isOpen()) pane.emoji.close();
        show(bar, true);
        write(false);
        pane.view.requestFocus();
        var i = first == null ? -1 : Albums.rowOf(pane.items, first.id());
        if (i >= 0) keys.cursor(i);
        changed();
    }

    void end() {
        if (!on) return;
        on = false;
        ticked.clear();
        show(bar, false);
        write(true);
        changed();
    }

    /** Esc or the cross: ticking ends and the write box has the keys again. */
    void cancel() {
        end();
        pane.compose.focus();
    }

    void toggle(Msg m) {
        if (m == null || !m.actionable()) return;
        // an album is ticked and unticked whole
        var ids = Albums.members(m).stream().map(Msg::id).toList();
        if (ticked.containsAll(ids)) ids.forEach(ticked::remove);
        else ticked.addAll(ids);
        changed();
    }

    /** The ticked messages in the order they were written. */
    List<Msg> chosen() {
        return Albums.flat(pane.items).stream().filter(m -> m.id() != null && ticked.contains(m.id())).toList();
    }

    void forward() {
        var w = ChatWindow.current(pane.data.hub);
        var chosen = chosen();
        if (chosen.isEmpty()) { say("Tick the messages to forward: Space or a click"); return; }
        if (w != null) ForwardPicker.open(w, chosen);
    }

    void changed() {
        var n = ticked.size();
        count.setText(n == 0 ? "Tick messages to forward" : n == 1 ? "1 selected" : n + " selected");
        version.set(version.get() + 1);
    }

    /** The window's keys, before anything else (see {@link MsgKeys}): true when one was ours. */
    boolean key(KeyEvent e) {
        return keys.key(e);
    }

    boolean escape() {
        return keys.escape();
    }

    Msg current() {
        return keys.current();
    }

    void say(String text) {
        var w = ChatWindow.current(pane.data.hub);
        if (w != null) w.status.setText(text);
    }

    /** The write box goes while ticking (the bar is in its place), and comes back after. */
    void write(boolean visible) {
        pane.wall.getChildren().stream().filter(n -> n.getStyleClass().contains("write-area")).forEach(n -> show(n, visible));
    }

    static void show(Node n, boolean on) {
        n.setVisible(on);
        n.setManaged(on);
    }
}
