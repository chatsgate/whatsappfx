package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Ask;
import javafx.stage.Window;

/**
 * "Delete for everyone?" before one of our own messages is deleted: Enter (or a click) deletes, Esc or Cancel keeps it. The menu
 * item that opens it was itself a deliberate choice, so the default button is the delete, as in WhatsApp's own dialog.
 */
final class DeleteAsk {

    private DeleteAsk() {}

    static boolean confirmed(Window owner, String text) {
        var shown = text == null ? "" : text.strip().replace('\n', ' ');
        if (shown.length() > 120) shown = shown.substring(0, 120) + "…";
        var ask = Ask.over(owner, "Delete message").head("Delete this message for everyone?");
        if (!shown.isEmpty()) ask.quote(shown);
        return ask.text("It goes from the chat on every phone and computer in it; they see \"This message was deleted\". "
                + "WhatsApp allows this for about 60 hours after sending.").danger("Delete for everyone").confirmed();
    }
}
