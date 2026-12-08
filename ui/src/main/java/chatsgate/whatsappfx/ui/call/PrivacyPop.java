package chatsgate.whatsappfx.ui.call;

import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import module java.base;

/**
 * The plain explanation behind the privacy indicator (a click on it, or F1): what is written down, who hears the sound, where the
 * text is kept, that the other person is not told, and every key of the window.
 */
final class PrivacyPop {

    final VBox node = new VBox(7);

    PrivacyPop() {
        node.getStyleClass().add("pop");
        node.setMaxSize(VBox.USE_PREF_SIZE, VBox.USE_PREF_SIZE);
        node.setVisible(false);
    }

    boolean showing() { return node.isVisible(); }

    void hide() { node.setVisible(false); }

    void show(String contact, boolean on, LiveEngine engine, boolean audio, String where, String keys, double width) {
        var kids = new ArrayList<Label>();
        kids.add(line(on ? "This call is being written down" : "This call is not being written down now", "pop-title"));
        if (on) {
            kids.add(line("Both sides: what you say and what " + contact + " says.", null));
            kids.add(line(engine == LiveEngine.LOCAL
                    ? "The engine on this " + chatsgate.whatsappfx.wire.Os.DEVICE + " writes it down now; the sound does not leave the " + chatsgate.whatsappfx.wire.Os.DEVICE + " for the transcript."
                    : "WhatsApp's encryption covers the call between you and " + contact + ". To write it down, this " + chatsgate.whatsappfx.wire.Os.DEVICE + " sends the sound on to "
                    + (engine == LiveEngine.GROQ_ALONE ? "Groq." : "Deepgram (the live words) and Groq (the better text a moment later)."), null));
        }
        kids.add(line("The text is kept on this " + chatsgate.whatsappfx.wire.Os.DEVICE + (where == null ? ", in the transcripts folder," : ":"), null));
        if (where != null) kids.add(line(where, "pop-path"));
        kids.add(line("with a copy beside the call in the chat's attachments folder.", null));
        if (audio) kids.add(line("The call's sound is recorded too, whatever the transcript switch says. Delete audio on the ended screen removes it.", null));
        kids.add(line(contact + " is not told by WhatsApp. In many places the law asks you to tell " + contact + ".", null));
        kids.add(line((on ? "F6 stops it now" : "F6 starts it") + "  ·  Esc closes this", "pop-dim"));
        kids.add(line("All keys: " + keys, "pop-dim"));
        node.getChildren().setAll(kids);
        node.setPrefWidth(width);
        node.setMaxWidth(width);
        node.setVisible(true);
    }

    static Label line(String s, String style) {
        var l = new Label(s);
        l.setWrapText(true);
        l.getStyleClass().add("pop-line");
        if (style != null) l.getStyleClass().add(style);
        return l;
    }
}
