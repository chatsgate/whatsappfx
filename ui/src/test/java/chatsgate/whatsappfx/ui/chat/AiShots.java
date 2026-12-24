package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.scene.control.Control;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** The AI pane for the pictures of AiPreview: opened in a mode with a wish and a draft put in by hand. */
public final class AiShots {

    private AiShots() {}

    public static void open(Hub h, boolean write, String wish, String draft) throws Exception {
        fx(() -> {
            var a = ChatWindow.current(h).ai;
            if (!a.open()) a.toggle();
            (write ? a.v.write : a.v.answer).setSelected(true);
            AiView.show(a.v.askBox, false);
            a.v.prompt.setText(wish);
            a.v.draft.setText(draft);
            a.v.said.setText(draft.isEmpty() ? "" : "Written from 12 messages. Read it, change what you like, then press Send.");
            a.refresh();
            return null;
        });
        ChatShots.settle(h);
    }

    public static void go(Hub h) throws Exception { fx(() -> { ChatWindow.current(h).ai.go(); return null; }); }

    public static void empty(Hub h) throws Exception { open(h, false, "", ""); }

    /** The controls that stick out of the pane at the right. */
    public static List<String> outside(Hub h) throws Exception {
        return fx(() -> {
            var pane = ChatWindow.current(h).ai.v.node;
            var right = pane.localToScene(pane.getLayoutBounds()).getMaxX();
            return pane.lookupAll(".button, .toggle-button, .label, .text-area").stream().filter(n -> n instanceof Control c && c.isVisible() && c.localToScene(c.getLayoutBounds()).getMaxX() > right + 0.5).map(Object::toString).toList();
        });
    }
}
