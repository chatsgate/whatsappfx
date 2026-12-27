package chatsgate.whatsappfx.ui.chat;

import javafx.scene.control.ListView;
import javafx.scene.control.skin.VirtualFlow;

/** What ListView itself lacks (the forward picker): make a row just visible. The chat list and the conversation are {@link RowList}s. */
final class Flows {

    private Flows() {}

    /** Scrolls only as far as needed, unlike {@code ListView.scrollTo}, which puts the row at the top. */
    static void reveal(ListView<?> view, int index) {
        if (view.lookup(".virtual-flow") instanceof VirtualFlow<?> f) f.scrollTo(index);
        else view.scrollTo(index);
    }
}
