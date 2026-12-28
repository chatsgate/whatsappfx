package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.*;

import java.util.function.Consumer;

/**
 * The chat list column under the bar: the search box right under it (as Vivaldi's address field), the filter chips with new chat
 * and the menu at the end of their row (the old "Personal" heading and its buttons are gone), then the list.
 */
final class ChatColumn {

    private ChatColumn() {}

    /** Lights the chip of the filter now on; one picked from the "More" menu is named on that chip. */
    static void chosen(Node more, String filter) {
        if (!(more instanceof Label label) || !(label.getParent() instanceof HBox row)) return;
        for (var n : row.getChildren()) n.getStyleClass().remove("on");
        var name = filter.equals("archived") ? "Archived" : filter.startsWith("list:") ? filter.substring(5) : null;
        label.setText(name == null ? "▾" : name + " ▾");
        var lit = name == null ? row.getChildren().getFirst() : label;
        lit.getStyleClass().add("on");
    }

    static VBox of(TextField search, ChatList list, Runnable newChat, Consumer<Node> menu, Consumer<Node> filterMenu) {
        var chips = new HBox(4); // the whole row must fit the column at its least, 300 px
        chips.setAlignment(Pos.CENTER_LEFT);
        chips.setPadding(new Insets(4, 8, 8, 8));
        var filters = new java.util.ArrayList<Label>();
        for (var c : new String[][]{{"all", "All"}, {"unread", "Unread"}, {"groups", "Groups"}}) {
            var chip = new Label(c[1]);
            chip.getStyleClass().add("filter-chip");
            if (c[0].equals("all")) chip.getStyleClass().add("on");
            chip.setMinWidth(Region.USE_PREF_SIZE);
            chip.setOnMouseClicked(e -> {
                list.chip(c[0]);
                for (var n : chips.getChildren()) n.getStyleClass().remove("on");
                for (var n : filters) if (n.getText().endsWith("▾")) n.setText("▾");
                chip.getStyleClass().add("on");
            });
            filters.add(chip);
        }
        var others = new Label("▾");
        Tips.on(others, "Archived chats and lists (Left in the empty search box)");
        others.setId("more-filters");
        others.getStyleClass().add("filter-chip");
        others.setMnemonicParsing(false);
        others.setMinWidth(30);
        others.setMaxWidth(100);
        others.setOnMouseClicked(e -> filterMenu.accept(others));
        filters.add(others);
        var grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        var add = Icons.button("plus", 18, "ink-on-accent", "New chat: type a name (F2)");
        add.getStyleClass().add("new-chat-button");
        square(add, 32);
        add.setOnMouseClicked(e -> newChat.run());
        var more = Icons.button("more", 20, "ink-text", "Menu");
        more.setOnMouseClicked(e -> menu.accept(more));
        square(more, 32);
        chips.getChildren().addAll(filters);
        chips.getChildren().addAll(grow, add, more);
        search.getStyleClass().add("search-box");
        var glass = Icons.of("search", 18, "ink-frame");
        glass.setMouseTransparent(true);
        var find = new StackPane(search, glass);
        StackPane.setAlignment(glass, Pos.CENTER_LEFT);
        StackPane.setMargin(glass, new Insets(0, 0, 0, 14));
        var side = new VBox(0, find, chips, list.view);
        VBox.setMargin(find, new Insets(4, 12, 6, 12));
        VBox.setVgrow(list.view, Priority.ALWAYS);
        side.getStyleClass().add("side");
        return side;
    }

    static void square(Region r, double size) {
        r.setMinSize(size, size);
        r.setPrefSize(size, size);
        r.setMaxSize(size, size);
    }
}
