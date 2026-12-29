package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Accounts;
import chatsgate.whatsappfx.daemon.call.LiveCalls;

import module java.base;

/**
 * The tray's Quit (PRP 0013). With a call in progress it asks first, and Enter or Esc keep the call: ending it takes a deliberate
 * choice. Either way the app stops the way {@code whatsappcli quit} does, so a call's recording is filed and its transcript saved
 * before the process ends.
 */
final class QuitAsk {

    private QuitAsk() {}

    static void quit(Accounts accounts) {
        var calls = LiveCalls.describe();
        if (calls.isEmpty() || ask(calls)) accounts.requestQuit();
    }

    static boolean ask(List<String> calls) {
        return Ask.over(null, "WhatsappFx").head("A call is in progress")
                .text(String.join(", ", calls) + " is in progress. Quitting ends it: its recording is filed and its transcript saved first, then WhatsappFx stops.")
                .danger("End the call and quit").no("Keep the call").safe().confirmed();
    }
}
