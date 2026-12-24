package chatsgate.whatsappfx.ui.compose;

import chatsgate.whatsappfx.core.Log;
import javafx.beans.value.ObservableBooleanValue;
import javafx.scene.Node;

import module java.base;

/**
 * The reply box of the chats window (PRP 0012): prosefx's editor with the writer's bar, dictation on F3, as fxterm-tabs has it, sending
 * WhatsApp text; or, when that editor cannot start (or WHATSAPPFX_REPLY_BOX=plain), the plain text box it replaced. The window talks
 * to either the same way. FX thread.
 */
public sealed interface Compose permits RichCompose, PlainCompose {

    static Compose create(Map<String, String> roles, boolean dark) {
        if ("plain".equalsIgnoreCase(System.getenv("WHATSAPPFX_REPLY_BOX"))) return new PlainCompose();
        try {
            return new RichCompose(roles, dark);
        } catch (LinkageError | RuntimeException e) {
            Log.warn("reply box: the prosefx editor did not start (" + e + "), so the plain text box is used");
            return new PlainCompose();
        }
    }

    /** The text field, for the write pill. */
    Node node();

    /** The formatting and dictation row under the pill, or null. */
    Node tools();

    boolean focused();

    void focus();

    /** What the box holds in its own form, to put back with {@link #restore} after a send failed. */
    String draft();

    void restore(String draft);

    /** What is sent: WhatsApp text, trimmed; empty when there is nothing to send. */
    String outgoing();

    /** WhatsApp text (a draft, a message to edit) into the box, the caret after it. */
    void set(String whatsappText);

    void clear();

    /** Text put in at the caret, as if typed (an emoji from the picker). */
    void insert(String text);

    ObservableBooleanValue empty();

    /** Shift+Enter: true when the box made the new line here, false when its editor makes it itself. */
    boolean newline();

    /** True when it has dictation: F3 in the box starts, pauses and resumes it. */
    boolean dictates();

    void dictate();

    /** Dictation is running (Enter then stops it rather than sending half a sentence). */
    boolean busy();

    /** Dictation is on, to watch: while it is, the pill's button is Send (it stops dictation, as Enter does), never the voice message's microphone. */
    default ObservableBooleanValue dictating() { return new javafx.beans.property.SimpleBooleanProperty(false); }

    /** Esc: stops dictation or leaves the suggestions; false when nothing was running. */
    boolean stop();

    /** Shift+F7: spelling and grammar, the next issue. */
    void nextIssue();

    /** Again after a change of theme or of the number's colour. */
    void restyle(Map<String, String> roles, boolean dark);

    /** The window is gone: dictation stops and the voice engine is let go. */
    void close();
}
