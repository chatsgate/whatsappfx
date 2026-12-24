package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/**
 * The messages from the keyboard (PRP 001A): the list could not be reached at all. Up in an empty write box puts a cursor on the
 * last message; there the arrows, Home and End move it, Enter or the Menu key opens its menu, O opens its
 * attachment or recording, Space starts ticking with it (and
 * ticks more while ticking, when Enter forwards), Esc goes back to the box. The window's other keys (F-keys, PgUp, PgDn) stay.
 */
final class MsgKeys {

    final Selection sel;
    final MessagePane pane;

    MsgKeys(Selection sel) {
        this.sel = sel;
        this.pane = sel.pane;
        // the Menu key (or Shift+F10) on the list: the menu of the message under the cursor
        pane.view.addEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> { if (e.isKeyboardTrigger()) { if (!sel.on) menu(current()); e.consume(); } });
    }

    /** Up in an empty write box: the cursor on the last message. */
    void enter() {
        if (pane.items.isEmpty()) return;
        pane.view.requestFocus();
        cursor(pane.items.size() - 1);
        sel.say("Enter: menu   O: open   1-7: react " + String.join("", MessageMenu.REACTIONS) + "   Space: tick   Esc: back");
    }

    /** The window's keys, before anything else: true when one was ours. */
    boolean key(KeyEvent e) {
        var c = e.getCode();
        if (e.isControlDown() || e.isAltDown() || e.isMetaDown()) return false;
        if (c == KeyCode.UP && !sel.on && pane.compose.focused() && pane.compose.empty().get() && !pane.attach.pending()) { enter(); e.consume(); return true; }
        // while ticking the write box is hidden: Enter from elsewhere (the search box) brings the keys back to the messages
        if (c == KeyCode.ENTER && sel.on && !pane.view.isFocused()) { pane.view.requestFocus(); e.consume(); return true; }
        if (!pane.view.isFocused()) return false;
        var at = pane.view.getSelectionModel().getSelectedIndex();
        switch (c) {
            case UP -> cursor(at < 0 ? pane.items.size() - 1 : at - 1);
            case DOWN -> cursor(at < 0 ? pane.items.size() - 1 : at + 1);
            case HOME -> cursor(0);
            case END -> cursor(pane.items.size() - 1);
            case SPACE -> { var m = current(); if (sel.on) sel.toggle(m); else if (m != null && m.actionable()) sel.start(m); }
            case O -> Attachments.open(pane, current());
            case ENTER -> { if (sel.on) sel.forward(); else menu(current()); }
            default -> {
                // 1 to 7 react to the message under the cursor (the same number again takes it away)
                var n = c.isDigitKey() ? c.getCode() - (c.isKeypadKey() ? KeyCode.NUMPAD1 : KeyCode.DIGIT1).getCode() : -1;
                var m = current();
                var w = ChatWindow.current(pane.data.hub);
                if (sel.on || n < 0 || n >= MessageMenu.REACTIONS.length || m == null || !m.actionable() || w == null) return false;
                var emoji = MessageMenu.REACTIONS[n];
                w.react(m, emoji.equals(m.reaction()) ? "" : emoji);
            }
        }
        e.consume();
        return true;
    }

    /** Esc: ticking ends first, then the cursor gives the keys back to the write box. */
    boolean escape() {
        if (sel.on) { sel.cancel(); return true; }
        if (pane.view.isFocused()) { pane.compose.focus(); return true; }
        return false;
    }

    Msg current() {
        var i = pane.view.getSelectionModel().getSelectedIndex();
        return i < 0 || i >= pane.items.size() ? null : pane.items.get(i);
    }

    void cursor(int i) {
        if (pane.items.isEmpty()) return;
        var at = Math.clamp(i, 0, pane.items.size() - 1);
        pane.view.getSelectionModel().select(at);
        pane.end.look();
        Flows.reveal(pane.view, at);
    }

    /** The menu of the message under the cursor, at its bubble (Enter, or the Menu key). */
    void menu(Msg m) {
        var w = ChatWindow.current(pane.data.hub);
        if (m == null || !m.menu() || w == null) return;
        var cell = pane.view.lookupAll(".list-cell").stream().filter(n -> n instanceof MessageCell mc && mc.getItem() == m).findFirst();
        var at = cell.map(n -> (Node) ((MessageCell) n).bubble).orElse(pane.view);
        MessageMenu.of(w, m).show(at, Side.BOTTOM, 0, 0);
    }
}
