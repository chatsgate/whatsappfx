package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.format.PhoneNumbers;
import javafx.scene.Cursor;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.text.Text;

import module java.base;

/** A phone number in a message: drawn like a link; a click offers to copy it, see who it is, open its chat, or start one. Nothing is sent. */
final class PhoneMenu {

    private PhoneMenu() {}

    static Text link(String number, String base) {
        var t = new Text(number);
        t.setStyle(base + RichText.ACCENT + " -fx-underline: true;");
        t.setCursor(Cursor.HAND);
        t.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY || !e.isStillSincePress()) return;
            e.consume();
            var w = ChatWindow.of(t);
            if (w == null) return;
            var menu = new ContextMenu();
            menu.setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(w.hub.colour()));
            menu.getItems().addAll(items(w, number));
            menu.show(t, e.getScreenX(), e.getScreenY());
        });
        return t;
    }

    static List<MenuItem> items(ChatWindow w, String number) {
        var out = new ArrayList<MenuItem>();
        out.add(MessageMenu.item("Copy number", () -> MessageMenu.copy(number)));
        var known = known(w.list.rows, number);
        var full = PhoneNumbers.international(number);
        var person = known != null ? known.jid : full != null ? full + "@s.whatsapp.net" : null;
        if (person != null) out.add(MessageMenu.item("Contact info", () -> ContactCard.show(w, person, known == null ? null : known.name)));
        if (known != null) out.add(MessageMenu.item("Open chat with this number", () -> w.goTo(known.jid)));
        else if (full != null) out.add(MessageMenu.item("Message this number", () -> w.startChat(full)));
        else {
            var why = MessageMenu.item("Message this number (needs the country code)", () -> {});
            why.setDisable(true);
            out.add(why);
        }
        return out;
    }

    /** The one chat of this number; null when there is none, or a local number fits more than one. */
    static ChatRow known(List<ChatRow> rows, String number) {
        var hits = rows.stream().filter(r -> !r.group && (PhoneNumbers.same(number, r.phone)
                || r.jid.endsWith("@s.whatsapp.net") && PhoneNumbers.same(number, r.jid.substring(0, r.jid.indexOf('@'))))).limit(2).toList();
        return hits.size() == 1 ? hits.getFirst() : null;
    }
}
