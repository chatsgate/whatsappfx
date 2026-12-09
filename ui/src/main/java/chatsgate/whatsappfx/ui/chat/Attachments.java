package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.ui.open.OpenMenu;
import chatsgate.whatsappfx.ui.open.Opener;
import javafx.application.Platform;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;

import module java.base;

/**
 * Opening what a message carries (PRP 001S): a photo or sticker in the app's own viewer, anything else (video, audio, document) in
 * the program for its kind; a call's recording, else its transcript. Downloads first when the file is not here.
 */
final class Attachments {

    private Attachments() {}

    static void open(MessagePane pane, Msg m) {
        if (m == null) return;
        var w = ChatWindow.current(pane.data.hub);
        if (m.call() != null) {
            var file = m.call().audio() != null ? m.call().audio() : m.call().transcript();
            CallBox.open(pane.data.hub.config, file, say(pane));
        } else if (!m.album().isEmpty()) {
            if (w != null) PhotoViewer.show(w, m.album().getFirst());
        } else if (m.pic() != null) {
            if (m.pic().still()) { if (w != null) PhotoViewer.show(w, m); }
            else with(pane, m.pic(), f -> Opener.open(pane.data.hub.config, f, say(pane)));
        }
    }

    /** "Open with": the file is fetched first when needed, since the choice is by its kind. */
    static Menu menu(MessagePane pane, Msg m) {
        var menu = new Menu("Open with");
        menu.setMnemonicParsing(false);
        var w = ChatWindow.current(pane.data.hub);
        var p = m.pic();
        if (p.file() != null && w != null) {
            menu.getItems().addAll(OpenMenu.items(pane.data.hub.config, w.stage, Path.of(p.file()), say(pane), false));
            return menu;
        }
        var get = new MenuItem("Download first (then open this menu again)");
        get.setOnAction(e -> with(pane, p, f -> say(pane).accept("downloaded: " + f.getFileName())));
        menu.getItems().add(get);
        return menu;
    }

    /** The status line, from any thread. */
    static Consumer<String> say(MessagePane pane) {
        return t -> Platform.runLater(() -> { var w = ChatWindow.current(pane.data.hub); if (w != null) w.status.setText(t); });
    }

    static void with(MessagePane pane, Pic p, Consumer<Path> then) {
        var say = say(pane);
        say.accept(p.file() != null ? "opening …" : "downloading into " + pane.data.hub.config.mediaRoot() + " …");
        pane.data.io.submit(() -> {
            try {
                var f = pane.data.fileOf(p);
                say.accept(p.file() != null ? "" : "saved in " + f.getParent());
                then.accept(f);
            } catch (Exception ex) {
                Log.warn("could not open the attachment: " + ex.getMessage());
                say.accept("could not open it: " + ex.getMessage());
            }
        });
    }
}
