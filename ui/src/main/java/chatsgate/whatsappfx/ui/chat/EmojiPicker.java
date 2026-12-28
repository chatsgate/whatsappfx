package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.ui.emoji.EmojiData;
import chatsgate.whatsappfx.ui.emoji.EmojiImages;
import chatsgate.whatsappfx.wire.Paths2;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import module java.base;

/**
 * The emoji panel over the write pill (PRP 0016), as WhatsApp opens it: a search box, the categories (recent first), the emoji in
 * colour. Keyboard first: type to search, the arrows choose, Enter puts the emoji in the box at the caret (the panel stays for
 * more), PgUp and PgDn (or Tab) change the category, Esc closes. The recent ones are kept in the app's home, emoji-recent.txt.
 */
final class EmojiPicker extends VBox {

    static final double CELL = 40, ICON = 28;
    static final int RECENT = 36;

    final TextField search = new TextField();
    final HBox tabs = new HBox(2);
    final TilePane grid = new TilePane();
    final ScrollPane scroll = new ScrollPane(grid);
    final List<String> recent = new ArrayList<>();
    final Consumer<String> onPick;
    List<String> shown = List.of();
    int tab, selected;

    EmojiPicker(Consumer<String> onPick) {
        this.onPick = onPick;
        getStyleClass().add("emoji-panel");
        search.setPromptText("Search emoji");
        search.getStyleClass().add("emoji-search");
        search.textProperty().addListener((o, was, now) -> fill());
        grid.setPrefTileWidth(CELL);
        grid.setPrefTileHeight(CELL);
        grid.setPadding(new Insets(4));
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.getStyleClass().add("emoji-scroll");
        var hint = new Label("Type to search   ←↑↓→ choose   Enter puts it in   PgUp PgDn category   Esc closes");
        hint.getStyleClass().addAll("emoji-hint", "key-hint");
        Keys.show(hint);
        tabs.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(search, tabs, scroll, hint);
        setSpacing(6);
        setPadding(new Insets(8, 10, 6, 10));
        setPrefHeight(300);
        setMinHeight(300);
        addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        loadRecent();
        tabs();
        tab = recent.isEmpty() ? 1 : 0;
    }

    void tabs() {
        var icons = new ArrayList<String>(List.of("🕘"));
        for (var c : EmojiData.CATEGORIES) icons.add(EmojiData.get().category(c).isEmpty() ? "?" : EmojiData.get().category(c).getFirst().emoji());
        for (var i = 0; i < icons.size(); i++) {
            var at = i;
            var t = new StackPane(picture(icons.get(i), 22));
            t.getStyleClass().add("emoji-tab");
            t.setPadding(new Insets(3, 6, 3, 6));
            Tooltip.install(t, new Tooltip(i == 0 ? "Recent" : EmojiData.CATEGORIES.get(i - 1)));
            t.setOnMouseClicked(e -> { tab = at; search.clear(); fill(); search.requestFocus(); });
            tabs.getChildren().add(t);
        }
    }

    /** The emoji of the current category, or what the search finds. */
    void fill() {
        var q = search.getText().strip();
        shown = !q.isEmpty() ? EmojiData.get().search(q, 240).stream().map(e -> e.emoji()).toList()
                : tab == 0 ? List.copyOf(recent) : EmojiData.get().category(EmojiData.CATEGORIES.get(tab - 1)).stream().map(e -> e.emoji()).toList();
        for (var i = 0; i < tabs.getChildren().size(); i++) tabs.getChildren().get(i).getStyleClass().remove("emoji-tab-on");
        if (q.isEmpty()) tabs.getChildren().get(tab).getStyleClass().add("emoji-tab-on");
        var cells = new ArrayList<Node>();
        for (var i = 0; i < shown.size(); i++) {
            var at = i;
            var c = new StackPane(picture(shown.get(i), ICON));
            c.getStyleClass().add("emoji-cell");
            c.setOnMouseClicked(e -> { select(at); pick(); });
            cells.add(c);
        }
        grid.getChildren().setAll(cells);
        selected = 0;
        select(0);
        scroll.setVvalue(0);
    }

    static Node picture(String emoji, double size) {
        var img = EmojiImages.of(emoji);
        if (img == null) { var l = new Label(emoji); l.setStyle("-fx-font-family: 'Segoe UI Emoji'; -fx-font-size: " + size * 0.8 + "px;"); return l; }
        var v = new ImageView(img);
        v.setFitWidth(size);
        v.setFitHeight(size);
        v.setSmooth(true);
        return v;
    }

    void key(KeyEvent e) {
        var c = e.getCode();
        var cols = Math.max(1, (int) ((grid.getWidth() - grid.getPadding().getLeft() - grid.getPadding().getRight()) / CELL));
        switch (c) {
            case LEFT -> select(selected - 1);
            case RIGHT -> select(selected + 1);
            case UP -> select(selected - cols);
            case DOWN -> select(selected + cols);
            case ENTER -> pick();
            case PAGE_UP, PAGE_DOWN, TAB -> { var back = c == KeyCode.PAGE_UP || c == KeyCode.TAB && e.isShiftDown(); tab = Math.floorMod(tab + (back ? -1 : 1), tabs.getChildren().size()); search.clear(); fill(); }
            default -> { return; }
        }
        e.consume();
    }

    void select(int i) {
        if (shown.isEmpty()) return;
        if (selected < grid.getChildren().size()) grid.getChildren().get(selected).getStyleClass().remove("emoji-cell-on");
        selected = Math.clamp(i, 0, shown.size() - 1);
        grid.getChildren().get(selected).getStyleClass().add("emoji-cell-on");
        var cols = Math.max(1, (int) ((grid.getWidth() - 8) / CELL));
        var y = (selected / cols) * CELL;
        var view = scroll.getViewportBounds().getHeight();
        var content = grid.getHeight();
        if (content > view && view > 0) {
            var top = scroll.getVvalue() * (content - view);
            if (y < top) scroll.setVvalue(y / (content - view));
            else if (y + CELL > top + view) scroll.setVvalue(Math.min(1, (y + CELL - view + 8) / (content - view)));
        }
    }

    void pick() {
        if (shown.isEmpty()) return;
        var emoji = shown.get(selected);
        onPick.accept(emoji);
        recent.remove(emoji);
        recent.addFirst(emoji);
        while (recent.size() > RECENT) recent.removeLast();
        var save = List.copyOf(recent);
        Thread.ofVirtual().start(() -> { try { Files.write(file(), save, StandardCharsets.UTF_8); } catch (Exception ignored) { } });
    }

    static Path file() { return Paths2.home().resolve("emoji-recent.txt"); }

    void loadRecent() {
        try {
            if (Files.exists(file())) recent.addAll(Files.readAllLines(file(), StandardCharsets.UTF_8).stream().filter(s -> !s.isBlank()).limit(RECENT).toList());
        } catch (Exception ignored) { }
    }

    /** Opens it with the search box focused; again from the category it was on. */
    void open() {
        if (grid.getChildren().isEmpty()) fill(); // built when first wanted: a hidden panel of hundreds of cells cost every chat window memory (PRP 001H)
        setVisible(true);
        setManaged(true);
        search.requestFocus();
    }

    void close() {
        setVisible(false);
        setManaged(false);
        grid.getChildren().clear();
        shown = List.of();
        selected = 0;
    }

    boolean isOpen() { return isVisible(); }
}
