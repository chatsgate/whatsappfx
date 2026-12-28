package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.open.Opener;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.image.Image;

import module java.base;

/**
 * The picture at the top of a contact or group card (PRP 002W): the small one at once, then the one in the full size WhatsApp keeps,
 * fetched once and shown sharp; a click (or F8) opens that file in the program the system uses for pictures. With no larger one, the
 * small one that is on disk is opened.
 */
final class CardPicture {

    private final ChatWindow window;
    private final String jid, none;
    private final Avatar avatar;
    private final Label note;
    /** The full-size picture on disk, once fetched. */
    private Path file;

    CardPicture(ChatWindow window, String jid, Avatar avatar, Label note, String none) {
        this.window = window;
        this.jid = jid;
        this.avatar = avatar;
        this.note = note;
        this.none = none;
        avatar.getStyleClass().add("info-picture");
        avatar.setOnMouseClicked(e -> open());
        Tips.on(avatar, "Open the picture in its full size", "F8");
        fetch(false);
    }

    void open() {
        if (file != null) show();
        else fetch(true);
    }

    private void show() {
        Opener.open(window.hub.config, file, t -> Platform.runLater(() -> note.setText(t)));
    }

    private void fetch(boolean open) {
        window.data.io.submit(() -> {
            var path = "";
            try {
                var reply = window.hub.connector.call("profile.picture", Map.of("jid", jid, "full", true), 60);
                if (reply.get("ok").getAsBoolean() && reply.getAsJsonObject("result").has("path")) path = reply.getAsJsonObject("result").get("path").getAsString();
            } catch (Exception e) {
                Log.warn("full picture not read: " + e.getMessage());
            }
            var got = path.isEmpty() ? null : Path.of(path);
            var img = got == null || !Files.isRegularFile(got) ? null : new Image(got.toUri().toString(), 480, 480, true, true, false);
            Platform.runLater(() -> {
                if (img != null && !img.isError()) { file = got; avatar.sharper(img); }
                if (!open) return;
                if (file != null) show();
                else note.setText(none);
            });
        });
    }
}
