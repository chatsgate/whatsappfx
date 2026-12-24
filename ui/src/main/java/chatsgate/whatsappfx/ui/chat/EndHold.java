package chatsgate.whatsappfx.ui.chat;

import javafx.application.Platform;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;

/**
 * Keeps the newest message in view. A list goes to its end once and does not stay there: a picture that comes in, a bar over the
 * messages, a pane beside them or a growing write box pushes the last message under the lower edge (PRP 0024). So after every
 * layout the list goes to its end again, for as long as the person has not scrolled away from it.
 */
final class EndHold {

    /** Layouts in a row in which the end was not reached before it is left alone. */
    static final int TRIES = 12;

    final ListView<?> view;
    private final Runnable pulse = this::afterLayout;
    private boolean on, look;
    private int tries;

    EndHold(ListView<?> view) {
        this.view = view;
        view.sceneProperty().addListener((o, was, now) -> {
            if (was != null) was.removePostLayoutPulseListener(pulse);
            if (now != null) now.addPostLayoutPulseListener(pulse);
        });
        view.addEventFilter(ScrollEvent.SCROLL, e -> look());
        view.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> look());
        view.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> look());
        view.addEventFilter(KeyEvent.KEY_PRESSED, e -> look());
    }

    /** To the end now, and stay there. */
    void hold() {
        on = true;
        look = false;
        tries = 0;
        toEnd();
    }

    /** Somebody or something moved the list on purpose: it is held at its end again only if that is where it now is. */
    void look() {
        look = true;
        on = false;
        Platform.requestNextPulse();
    }

    boolean held() { return on; }

    private void toEnd() {
        if (view.getItems().isEmpty()) return;
        view.scrollTo(view.getItems().size() - 1);
        Platform.requestNextPulse();
    }

    private void afterLayout() {
        if (!on && !look || view.getItems().isEmpty()) return;
        var end = atEnd();
        if (look) {
            look = false;
            on = end;
        } else if (!end && tries < TRIES) {
            tries++;
            toEnd();
            return;
        }
        if (end) tries = 0;
    }

    /** The last message is whole above the lower edge; one taller than the view shows from its top. */
    boolean atEnd() {
        var f = Flows.flow(view);
        var c = f == null ? null : f.getLastVisibleCell();
        if (c == null || c.getIndex() < view.getItems().size() - 1) return false;
        return c.getLayoutY() + c.getHeight() - f.getHeight() < 2 || c.getHeight() > f.getHeight() && c.getLayoutY() < 2;
    }
}
