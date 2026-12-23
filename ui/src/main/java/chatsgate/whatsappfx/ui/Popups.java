package chatsgate.whatsappfx.ui;

import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * A menu, a tooltip or a window of its own still open when its window closes (PRP 001H). JavaFX hides those itself, but only after the
 * window's own "hidden" handler, and a handler that takes the scene away makes that fail half-way: the popup stays on JavaFX's list of
 * what follows the screens, for as long as the app runs, and it holds its window. So they are hidden first.
 */
public final class Popups {

    private Popups() {}

    /** From now on whatever is open for {@code stage} is hidden just before it is. FX thread. */
    public static void closeWith(Stage stage) {
        stage.addEventFilter(WindowEvent.WINDOW_HIDING, e -> { if (e.getTarget() == stage) hideOf(stage); });
    }

    static void hideOf(Window closing) {
        for (var w : Window.getWindows().toArray(Window[]::new)) if (owner(w) == closing) w.hide();
    }

    static Window owner(Window w) {
        return w instanceof PopupWindow p ? p.getOwnerWindow() : w instanceof Stage s ? s.getOwner() : null;
    }
}
