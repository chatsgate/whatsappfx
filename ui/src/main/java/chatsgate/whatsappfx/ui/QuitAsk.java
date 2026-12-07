package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Accounts;
import chatsgate.whatsappfx.daemon.call.LiveCalls;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;

/**
 * The tray's Quit (PRP 0013). With a call in progress it asks first, and Enter or Esc keep the call: ending it takes a deliberate
 * choice. Either way the app stops the way {@code whatsappcli quit} does, so a call's recording is filed and its transcript saved
 * before the process ends.
 */
final class QuitAsk {

    private QuitAsk() {}

    static void quit(Accounts accounts) {
        var calls = LiveCalls.describe();
        if (calls.isEmpty()) { accounts.requestQuit(); return; }
        var end = new ButtonType("End the call and quit", ButtonBar.ButtonData.OTHER);
        var keep = new ButtonType("Keep the call", ButtonBar.ButtonData.CANCEL_CLOSE);
        var a = new Alert(Alert.AlertType.WARNING, String.join(", ", calls) + " is in progress. Quitting ends it: its recording is filed and"
                + " its transcript saved first, then WhatsappFx stops.", end, keep);
        a.setTitle("WhatsappFx");
        a.setHeaderText("A call is in progress");
        ((Button) a.getDialogPane().lookupButton(end)).setDefaultButton(false);
        ((Button) a.getDialogPane().lookupButton(keep)).setDefaultButton(true);
        if (a.showAndWait().orElse(keep) == end) accounts.requestQuit();
    }
}
