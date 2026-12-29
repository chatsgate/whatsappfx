package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.open.OpenMenu;
import chatsgate.whatsappfx.ui.open.Opener;
import javafx.geometry.Side;
import javafx.scene.control.ContextMenu;

import module java.base;

/** The saved transcript from the call window: open it (F9), choose the app (F11), show it in its folder (F6). */
final class CallFiles {

    private CallFiles() {}

    static void open(CallWindow w) {
        var f = saved(w);
        if (f != null) Opener.open(w.setup.config, f, say(w));
    }

    static void reveal(CallWindow w) {
        var f = saved(w);
        if (f != null) Opener.reveal(f, say(w));
    }

    static void choose(CallWindow w) {
        var f = saved(w);
        if (f == null || w.setup.config == null) return;
        var menu = new ContextMenu();
        menu.setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(w.setup.colour));
        menu.getItems().addAll(OpenMenu.items(w.setup.config, w.stage, f, say(w), true));
        var button = w.endedPanel.buttons.get("F11");
        if (button != null) menu.show(button, Side.TOP, 0, 0);
    }

    private static Path saved(CallWindow w) {
        return w.feed == null ? null : w.feed.saved();
    }

    private static Consumer<String> say(CallWindow w) {
        return t -> javafx.application.Platform.runLater(() -> w.toast.show(t, null, null, 5));
    }
}
