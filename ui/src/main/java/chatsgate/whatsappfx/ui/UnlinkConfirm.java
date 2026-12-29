package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.Palette;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import module java.base;

/**
 * The question before a number is unlinked. Unlinking ends the link on the phone too and only the phone can undo it, and with
 * several numbers it is easy to press it in the wrong window, so the question names the number, its colour and its window title,
 * and the focus starts on Cancel: Enter at once, or Esc, changes nothing. To unlink, move to "Unlink" (Tab or an arrow) and press
 * Enter. It acts only on the number of the window it was asked from, and asking again while it is open does nothing.
 */
final class UnlinkConfirm {

    private static final Set<Hub> OPEN = ConcurrentHashMap.newKeySet();

    private UnlinkConfirm() {}

    /** Asks about {@code hub}; {@code yes} runs only on a confirmed unlink. A second ask for the same number while one is open is ignored. */
    static void ask(Hub hub, Stage owner, Runnable yes) {
        if (!OPEN.add(hub)) return;
        try {
            var colour = new HBox(8, Look.swatch(hub.colour(), 12), fact(Palette.nameOf(hub.colour())));
            colour.setAlignment(Pos.CENTER_LEFT);
            var facts = new VBox(4,
                    line("Number", fact(hub.ownUser() == null ? "(not linked)" : "+" + hub.ownUser())),
                    line("Window", fact(hub.title())),
                    line("Colour", colour));
            var unlink = Ask.over(owner, "Unlink " + hub.title()).head("Unlink this number?").add(facts)
                    .text("This also removes the link on the phone. Only the phone can link it again, and that costs a full history sync.")
                    .danger("Unlink").safe().confirmed();
            if (unlink) yes.run();
        } finally {
            OPEN.remove(hub);
        }
    }

    private static Label fact(String value) {
        var v = new Label(value);
        v.getStyleClass().add("ask-fact");
        return v;
    }

    private static HBox line(String name, javafx.scene.Node value) {
        var n = new Label(name);
        n.setMinWidth(70);
        n.getStyleClass().add("ask-fact-name");
        var row = new HBox(8, n, value);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
