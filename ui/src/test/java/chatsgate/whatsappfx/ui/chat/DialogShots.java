package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.stage.Stage;

/** The chat window's dialogs, for DialogsPreview. FX thread. */
public final class DialogShots {

    private DialogShots() {}

    public static Stage window(Hub h) { return ChatWindow.current(h).stage; }

    public static boolean delete(Hub h, String text) { return DeleteAsk.confirmed(window(h), text); }
}
