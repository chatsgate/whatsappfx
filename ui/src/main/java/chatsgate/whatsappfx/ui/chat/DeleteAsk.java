package chatsgate.whatsappfx.ui.chat;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/**
 * "Delete for everyone?" before one of our own messages is deleted: Enter (or a click) deletes, Esc or Cancel keeps it. The menu
 * item that opens it was itself a deliberate choice, so the default button is the delete, as in WhatsApp's own dialog.
 */
final class DeleteAsk {

    static final ButtonType DELETE = new ButtonType("Delete for everyone", ButtonBar.ButtonData.OK_DONE),
            KEEP = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);

    private DeleteAsk() {}

    static boolean confirmed(Window owner, String text) {
        var shown = text == null ? "" : text.strip().replace('\n', ' ');
        if (shown.length() > 120) shown = shown.substring(0, 120) + "…";
        var ask = new Alert(Alert.AlertType.CONFIRMATION, "", KEEP, DELETE);
        ask.initOwner(owner);
        ask.setTitle("Delete for everyone");
        ask.setHeaderText("Delete this message for everyone?");
        ask.setContentText("“" + shown + "”\n\nIt goes from the chat on every phone and computer in it; they see \"This message was deleted\". "
                + "WhatsApp allows this for about 60 hours after sending.\n\nEnter deletes, Esc keeps it.");
        return ask.showAndWait().filter(b -> b == DELETE).isPresent();
    }
}
