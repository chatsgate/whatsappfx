package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;

/**
 * The filters beyond the chips: Archived, then the WhatsApp lists and Business labels. From the "More" chip, or Left in the empty
 * search box; arrows and Enter choose.
 */
final class FilterMenu {

    private FilterMenu() {}

    static void show(ChatWindow w, Node at) {
        var m = new ContextMenu();
        m.setStyle(Theme.css(w.hub.colour()));
        m.getItems().add(MessageMenu.item("All chats", () -> pick(w, at, "all")));
        m.getItems().add(MessageMenu.item("Archived", () -> pick(w, at, "archived")));
        for (var l : w.hub.lists.all()) m.getItems().add(MessageMenu.item(l.name(), () -> pick(w, at, "list:" + l.name())));
        m.show(at, Side.BOTTOM, 0, 0);
    }

    /** The chip says which filter of the menu is on. */
    private static void pick(ChatWindow w, Node at, String filter) {
        w.list.chip(filter);
        ChatColumn.chosen(at, filter);
    }
}
