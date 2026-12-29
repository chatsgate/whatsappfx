package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.theme.Scale;
import chatsgate.whatsappfx.ui.open.OpenMenu;
import java.nio.file.Path;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.layout.HBox;
import javafx.scene.text.TextFlow;

/**
 * What a right click on a message offers: copy it, copy or open its links, reply quoting it, react, star, and edit
 * when it is our own text sent in the last 15 minutes (WhatsApp refuses later edits). Writes go through the window.
 */
final class MessageMenu {

    /** In the order of the number keys 1 to 7 on the message cursor. */
    static final String[] REACTIONS = {"👍", "👌", "❤️", "😂", "😮", "😢", "🙏"};
    static final long EDIT_WINDOW_S = 15 * 60, DELETE_WINDOW_S = 60 * 3600;

    private MessageMenu() {}

    static ContextMenu of(ChatWindow w, Msg m) {
        var menu = new ContextMenu();
        menu.setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(w.hub.colour()));
        if (m.call() != null) {
            files(w, menu, "Recording", m.call().audio());
            files(w, menu, "Transcript", m.call().transcript());
            return menu;
        }
        menu.getItems().add(quick(w, m, menu));
        if (m.pic() != null) {
            menu.getItems().add(item("Open  (O)", () -> Attachments.open(w.pane, m)));
            menu.getItems().add(Attachments.menu(w.pane, m));
        }
        var picked = TextSelect.active();
        if (picked != null && picked.msg == m && picked.any()) {
            var words = picked.text();
            menu.getItems().add(item("Copy selection", () -> copy(words)));
        }
        menu.getItems().add(item("Copy text", () -> copy(m.plain())));
        var links = RichText.linksIn(m.plain());
        for (var link : links.stream().limit(3).toList()) {
            var shown = link.length() > 48 ? link.substring(0, 48) + "…" : link;
            menu.getItems().add(item("Open link  " + shown, () -> RichText.open(link)));
            menu.getItems().add(item("Copy link  " + shown, () -> copy(link)));
        }
        for (var number : chatsgate.whatsappfx.ui.format.PhoneNumbers.in(m.plain()).stream().limit(3).toList()) {
            var sub = new Menu("Number  " + number.text());
            sub.setMnemonicParsing(false);
            sub.getItems().addAll(PhoneMenu.items(w, number.text()));
            menu.getItems().add(sub);
        }
        menu.getItems().add(new SeparatorMenuItem());
        menu.getItems().add(item("Reply", () -> w.startReply(m)));
        menu.getItems().add(item("Forward…", () -> w.pane.select.start(m)));
        var react = new Menu("React");
        for (var r : REACTIONS) react.getItems().add(item(r, () -> w.react(m, r)));
        if (m.reaction() != null && !m.reaction().isBlank()) react.getItems().add(item("Remove my reaction", () -> w.react(m, "")));
        menu.getItems().add(react);
        menu.getItems().add(item(m.starred() ? "Unstar" : "Star", () -> w.star(m, !m.starred())));
        var age = System.currentTimeMillis() / 1000 - m.ts();
        // an album's row stands for several messages: edit and delete are one photo's, from its tile or the viewer's menu
        var one = m.album().isEmpty();
        if (one && m.fromMe() && !m.plain().startsWith("📎") && age < EDIT_WINDOW_S) menu.getItems().add(item("Edit", () -> w.startEdit(m)));
        if (one && deletable(m, age)) {
            menu.getItems().add(new SeparatorMenuItem());
            menu.getItems().add(item("Delete for everyone…", () -> w.confirmDelete(m)));
        }
        menu.getItems().forEach(i -> i.setMnemonicParsing(false));
        return menu;
    }

    private static void files(ChatWindow w, ContextMenu menu, String what, String file) {
        if (file == null) return;
        var sub = new Menu(what);
        sub.setMnemonicParsing(false);
        sub.getItems().addAll(OpenMenu.items(w.hub.config, w.stage, Path.of(file), w.status::setText, true));
        menu.getItems().add(sub);
    }

    /**
     * Delete for everyone: only our own messages (the connector revokes as the sender; deleting someone else's as a group admin is
     * not built), and only while WhatsApp still allows it, about 60 hours after sending. A refusal shows in the status line.
     */
    static boolean deletable(Msg m, long ageSeconds) {
        return m.fromMe() && m.actionable() && ageSeconds < DELETE_WINDOW_S;
    }

    /** The reactions in one row at the top, one click each (the "React" list below is the keyboard's way). */
    private static CustomMenuItem quick(ChatWindow w, Msg m, ContextMenu menu) {
        var row = new HBox(4);
        for (var r : REACTIONS) {
            var face = new TextFlow();
            face.getChildren().setAll(Emoji.texts(r, Scale.HEAD));
            face.getStyleClass().add("quick-react");
            face.setOnMouseClicked(e -> { menu.hide(); w.react(m, r.equals(m.reaction()) ? "" : r); });
            row.getChildren().add(face);
        }
        return new CustomMenuItem(row, false);
    }

    static MenuItem item(String text, Runnable action) {
        var i = new MenuItem(text);
        i.setMnemonicParsing(false);
        i.setOnAction(e -> action.run());
        return i;
    }

    static void copy(String text) {
        var c = new ClipboardContent();
        c.putString(text == null ? "" : text);
        Clipboard.getSystemClipboard().setContent(c);
    }
}
