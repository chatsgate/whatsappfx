package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.event.Event;
import javafx.scene.control.Labeled;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** The reply box of PRP 0012 inside a chats window opened by {@link ChatShots}: what it holds, keys sent to it, pictures of it. */
public final class ComposeShots {

    private ComposeShots() {}

    static ChatWindow w(Hub h) { return ChatWindow.current(h); }

    /** FX thread: the reply box's node, and the write pill around it. */
    public static javafx.scene.Node composeNode(Hub h) { return w(h).pane.compose.node(); }

    public static javafx.scene.Node pill(Hub h) { return w(h).pane.node.lookup(".write-pill"); }

    public static String kind(Hub h) throws Exception { return fx(() -> w(h).pane.compose.getClass().getSimpleName()); }

    public static String outgoing(Hub h) throws Exception { return fx(() -> w(h).pane.compose.outgoing()); }

    public static String draftText(Hub h) throws Exception { return fx(() -> w(h).pane.compose.draft()); }

    public static boolean empty(Hub h) throws Exception { return fx(() -> w(h).pane.compose.empty().get()); }

    public static boolean focused(Hub h) throws Exception { return fx(() -> w(h).pane.compose.focused()); }

    public static boolean searchFocused(Hub h) throws Exception { return fx(() -> w(h).search.isFocused()); }

    /** The editor's own height (the box around it adds 2 px). */
    public static double height(Hub h) throws Exception { ChatShots.settle(h); return fx(() -> w(h).pane.compose.node().lookup(".pm-view").getLayoutBounds().getHeight()); }

    /** The editor's blocks as drawn: style classes, height and preferred height at the current width. */
    public static String blocks(Hub h) throws Exception {
        return fx(() -> {
            var doc = (javafx.scene.layout.Region) w(h).pane.compose.node().lookup(".pm-doc");
            var model = ((prosefx.view.DocView) w(h).pane.compose.node().lookup(".pm-view")).model().state().getDoc();
            var sb = new StringBuilder("model " + model.getChildCount() + " blocks " + model.getContent() + "; doc pref " + doc.prefHeight(doc.getWidth()) + " at width " + doc.getWidth() + ":");
            for (var n : doc.getChildrenUnmodifiable()) sb.append(" [").append(n.getStyleClass()).append(' ').append(n.getLayoutBounds().getHeight()).append('/').append(n.prefHeight(doc.getWidth())).append(']');
            return sb.toString();
        });
    }

    /** Where the send button's bottom is against the editor's, in the window: they end together when the icons sit on the last line. */
    public static double sendBelowEditor(Hub h) throws Exception {
        return fx(() -> {
            var pill = w(h).pane.node.lookup(".write-pill");
            var ed = w(h).pane.compose.node();
            var send = ((javafx.scene.Parent) pill).getChildrenUnmodifiable().getLast();
            return send.localToScene(send.getLayoutBounds()).getMaxY() - ed.localToScene(ed.getLayoutBounds()).getMaxY();
        });
    }

    public static String editorColour(Hub h, String token) throws Exception {
        return fx(() -> ((prosefx.view.DocView) w(h).pane.compose.node().lookup(".pm-view")).theme().colour(token));
    }

    public static void draft(Hub h, String jid, String text) throws Exception { fx(() -> { ChatWindow.draft(h, jid, text); return null; }); ChatShots.settle(h); }

    public static void clear(Hub h) throws Exception { fx(() -> { w(h).pane.compose.clear(); return null; }); ChatShots.settle(h); }

    public static void focusSearch(Hub h) throws Exception { fx(() -> { w(h).search.requestFocus(); return null; }); }

    public static void focusBox(Hub h) throws Exception { fx(() -> { w(h).pane.compose.focus(); return null; }); }

    /** The texts of every labelled control under the nodes of this style class (the tools row, the keys line). */
    public static List<String> texts(Hub h, String styleClass) throws Exception {
        return fx(() -> w(h).stage.getScene().getRoot().lookupAll("." + styleClass).stream()
                .flatMap(n -> n.lookupAll("*").stream()).filter(x -> x instanceof Labeled).map(x -> ((Labeled) x).getText())
                .filter(t -> t != null && !t.isBlank()).distinct().toList());
    }

    /** A key pressed on what has the focus: through the window's own filters first, as a real one goes. */
    public static void press(Hub h, KeyCode code, boolean shift, boolean shortcut) throws Exception {
        fx(() -> {
            Event.fireEvent(w(h).stage.getScene().getFocusOwner(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, shortcut, false, false));
            return null;
        });
        ChatShots.settle(h);
    }

    public static void type(Hub h, String text) throws Exception {
        fx(() -> {
            var target = w(h).stage.getScene().getFocusOwner();
            text.codePoints().forEach(cp -> Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_TYPED, Character.toString(cp), "", KeyCode.UNDEFINED, false, false, false, false)));
            return null;
        });
        ChatShots.settle(h);
    }

    /** The write area (the tools row and the pill) on its wallpaper with a strip of the messages above, cut from the whole window. */
    public static Image writeArea(Hub h) throws Exception {
        var all = ChatShots.snap(h);
        return fx(() -> {
            var area = w(h).pane.node.lookup(".write-area");
            var b = area.localToScene(area.getLayoutBounds());
            var top = (int) Math.max(0, b.getMinY() - 40);
            return new WritableImage(all.getPixelReader(), (int) b.getMinX(), top, (int) b.getWidth(), (int) Math.min(all.getHeight() - top, b.getMaxY() - top));
        });
    }
}
