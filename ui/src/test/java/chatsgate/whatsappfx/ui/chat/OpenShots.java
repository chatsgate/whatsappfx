package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** PRP 001S: the photo viewer and the menus, inside a chats window opened by {@link ChatShots}. */
public final class OpenShots {

    private OpenShots() {}

    static Msg msg(Hub h, String id) {
        return ChatWindow.current(h).pane.items.stream().filter(m -> id.equals(m.id())).findFirst().orElseThrow();
    }

    public static void open(Hub h, String id) throws Exception { fx(() -> { Attachments.open(ChatWindow.current(h).pane, msg(h, id)); return null; }); }

    /** "n of m", the note, whether the file is there; or "closed". */
    public static String viewer() throws Exception {
        return fx(() -> PhotoViewer.open == null ? "closed" : PhotoViewer.open.where.getText() + "|" + PhotoViewer.open.note.getText() + "|" + (PhotoViewer.open.file != null));
    }

    public static void viewerKey(KeyCode code) throws Exception {
        fx(() -> { PhotoViewer.open.key(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)); return null; });
    }

    public static Image viewerShot() throws Exception { return fx(() -> PhotoViewer.open.stage.getScene().snapshot(null)); }

    public static List<String> menu(Hub h, String id) throws Exception {
        return fx(() -> MessageMenu.of(ChatWindow.current(h), msg(h, id)).getItems().stream().map(OpenShots::text).toList());
    }

    static String text(MenuItem i) {
        return String.valueOf(i.getText()) + (i instanceof Menu m ? m.getItems().stream().map(OpenShots::text).toList().toString() : "");
    }
}
