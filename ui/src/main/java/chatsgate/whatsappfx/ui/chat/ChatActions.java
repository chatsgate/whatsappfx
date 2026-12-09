package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.ChatStates;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;

import java.util.List;

/**
 * What can be done to a chat as a whole: pin it, mark it unread or read, put it on lists (labels). Right click on its row, or Right in the empty search box
 * (or the Menu key) for the chosen chat; the menu is driven with the arrows and Enter.
 */
final class ChatActions {

    private ChatActions() {}

    static List<MenuItem> items(ChatWindow w, ChatRow row) {
        if (w.hub.archive()) return List.of(); // read only
        var pinned = row.pinned > 0;
        var waiting = row.unread > 0 || row.marked;
        var pin = MessageMenu.item(pinned ? "Unpin chat" : "Pin chat", () -> w.write(pinned ? "unpinning" : "pinning", () -> {
            w.hub.app.allow("write");
            ChatStates.pin(w.hub, row.jid, !pinned);
        }, w::reload));
        var mark = MessageMenu.item(waiting ? "Mark as read" : "Mark as unread", () -> mark(w, row.jid, waiting));
        var out = new java.util.ArrayList<MenuItem>(List.of(pin, mark));
        var lists = new Menu("Lists and labels");
        for (var l : w.hub.lists.all()) {
            var item = new CheckMenuItem(l.name());
            item.setMnemonicParsing(false);
            item.setSelected(row.lists.contains(l.name()));
            if (!l.editable()) { // Favourites: seen here, changed on the phone
                item.setText(l.name() + "  (view only: change on the phone)");
                item.setDisable(true);
                lists.getItems().add(item);
                continue;
            }
            item.setOnAction(e -> {
                var on = item.isSelected();
                w.write(on ? "adding to " + l.name() : "removing from " + l.name(), () -> {
                    w.hub.app.allow("write");
                    w.hub.lists.set(w.hub, l.id(), row.jid, on);
                }, w::reload);
            });
            lists.getItems().add(item);
        }
        if (!lists.getItems().isEmpty()) out.add(lists);
        return out;
    }

    static void mark(ChatWindow w, String jid, boolean asRead) {
        w.write(asRead ? "marking as read" : "marking as unread", () -> {
            w.hub.app.allow("write");
            ChatStates.mark(w.hub, jid, asRead);
        }, w::reload);
    }

    static void menu(ChatWindow w, ChatRow row, Node at, double x, double y) {
        var all = items(w, row);
        if (all.isEmpty()) return;
        var m = new ContextMenu();
        m.setStyle(Theme.css(w.hub.colour()));
        m.getItems().addAll(all);
        if (x < 0) m.show(at, Side.BOTTOM, 40, 0);
        else m.show(at, x, y);
    }

    /** The menu of the chosen chat, at its row (keyboard). */
    static void menuOfSelected(ChatWindow w) {
        var row = w.list.selected();
        if (row == null) return;
        var cell = w.list.view.lookupAll(".list-cell").stream().filter(n -> n instanceof ChatCell c && c.getItem() == row).findFirst();
        menu(w, row, cell.orElse(w.list.view), -1, -1);
    }
}
