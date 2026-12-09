package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.image.Image;

import module java.base;

/** The chats window for the pictures and checks of PRP 0010: opened on a chat, sized, measured, pictured. */
public final class ChatShots {

    public static final List<String> BAR = List.of("icon", "title", "minimise", "maximise", "close");

    private ChatShots() {}

    /** Opens the window of {@code hub} on {@code jid} at {@code w} x {@code h} and waits until its messages are drawn. */
    public static void open(Hub hub, String jid, double w, double h) throws Exception {
        fx(() -> { ChatWindow.show(hub, jid); var c = ChatWindow.current(hub); c.stage.setMaximized(false); c.stage.setWidth(w); c.stage.setHeight(h); return null; });
        for (var i = 0; i < 100 && !fx(() -> ChatWindow.current(hub).pane.items.size() > 0 && ChatWindow.current(hub).list.rows.size() > 0); i++) Thread.sleep(100);
        settle(hub);
    }

    public static void size(Hub hub, double w, double h) throws Exception {
        fx(() -> { var c = ChatWindow.current(hub).stage; c.setWidth(w); c.setHeight(h); return null; });
        settle(hub);
    }

    public static void thickness(Hub hub, int t) throws Exception {
        fx(() -> { ChatWindow.current(hub).frame.thickness(t); return null; });
        settle(hub);
    }

    public static void settle(Hub hub) throws Exception {
        Thread.sleep(250);
        fx(() -> { var r = ChatWindow.current(hub).stage.getScene().getRoot(); r.applyCss(); r.layout(); r.layout(); return null; });
        Thread.sleep(100);
    }

    public static Image snap(Hub hub) throws Exception {
        settle(hub);
        return fx(() -> ChatWindow.current(hub).stage.getScene().snapshot(null));
    }

    /** Where the icon, the title and the three buttons are, from the window's top-left corner: x, y, width, height. */
    public static Map<String, Bounds> bar(Hub hub) throws Exception {
        return fx(() -> {
            var b = ChatWindow.current(hub).frame.bar;
            var heading = (javafx.scene.Parent) b.lookup(".vertbar-heading");
            var out = new LinkedHashMap<String, Bounds>();
            out.put("icon", scene(heading.getChildrenUnmodifiable().getFirst()));
            out.put("title", scene(b.lookup(".vertbar-title")));
            for (var n : new String[]{"minimise", "maximise", "close"}) out.put(n, scene(b.lookup("#vertbar-" + n)));
            return out;
        });
    }

    public static String rootStyle(Hub hub) throws Exception { return fx(() -> ChatWindow.current(hub).stage.getScene().getRoot().getStyle()); }

    public static Bounds card(Hub hub) throws Exception { return fx(() -> scene(ChatWindow.current(hub).frame.card)); }

    public static Bounds strip(Hub hub) throws Exception { return fx(() -> scene(ChatWindow.current(hub).frame.strip)); }

    /** The window's own title and the bar's, which must be the same. */
    public static List<String> titles(Hub hub) throws Exception {
        return fx(() -> List.of(ChatWindow.current(hub).stage.getTitle(), ((javafx.scene.control.Label) ChatWindow.current(hub).frame.bar.lookup(".vertbar-title")).getText()));
    }

    public static boolean titleShown(Hub hub) throws Exception { return fx(() -> ChatWindow.current(hub).frame.bar.lookup(".vertbar-title").isVisible()); }

    public static int badges(Hub hub) throws Exception { return fx(() -> ChatWindow.current(hub).frame.numbers.isVisible() ? ChatWindow.current(hub).frame.numbers.getChildren().size() : 0); }

    public static void close(Hub hub) throws Exception { fx(() -> { ChatWindow.close(hub); return null; }); }

    /** What the open chat holds, as plain maps (id, text, reactions, edited, deleted, quoteWho, forwarded, first). */
    public static List<Map<String, Object>> items(Hub hub) throws Exception {
        return fx(() -> ChatWindow.current(hub).pane.items.stream().map(m -> {
            var o = new LinkedHashMap<String, Object>();
            o.put("id", m.id());
            o.put("text", m.text() == null ? null : People.plain(m.text()));
            o.put("reactions", m.reactions());
            o.put("edited", m.edited());
            o.put("deleted", m.deleted());
            o.put("quoteWho", m.quoteWho());
            o.put("forwarded", m.forwarded());
            o.put("first", m.first());
            return (Map<String, Object>) o;
        }).toList());
    }

    /** How many nodes of the message list matching {@code selector} are drawn (visible, in a shown cell). */
    public static int visible(Hub hub, String selector) throws Exception {
        settle(hub);
        return fx(() -> (int) ChatWindow.current(hub).pane.view.lookupAll(selector).stream().filter(ChatShots::shown).count());
    }

    /** How many shown cells hold the first message of a run. */
    public static int firsts(Hub hub) throws Exception {
        return fx(() -> (int) ChatWindow.current(hub).pane.view.lookupAll(".list-cell").stream()
                .filter(n -> n instanceof MessageCell c && c.getItem() != null && c.isVisible() && c.getItem().first()).count());
    }

    /**
     * PRP 0027: Shift+F2 on the window as a person would press it, the words typed into the bar, then {@code enters} presses of
     * Enter in it. Returns whether the bar is shown, its count text and the id of the outlined match.
     */
    public static List<String> find(Hub hub, String words, int enters) throws Exception {
        settle(hub);
        fx(() -> {
            var scene = ChatWindow.current(hub).stage.getScene();
            var target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene.getRoot();
            javafx.event.Event.fireEvent(target, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.F2, true, false, false, false));
            ChatWindow.current(hub).pane.find.field.setText(words);
            return null;
        });
        Thread.sleep(800); // the lookup runs off the FX thread
        settle(hub);
        for (int i = 0; i < enters; i++) {
            fx(() -> {
                var f = ChatWindow.current(hub).pane.find.field;
                javafx.event.Event.fireEvent(f, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER, false, false, false, false));
                return null;
            });
            Thread.sleep(500);
            settle(hub);
        }
        return fx(() -> {
            var f = ChatWindow.current(hub).pane.find;
            var out = new ArrayList<String>();
            out.add(String.valueOf(f.open()));
            out.add(f.count.getText());
            out.add(String.valueOf(f.current));
            return out;
        });
    }

    /** Esc in the find bar. */
    public static void closeFind(Hub hub) throws Exception {
        fx(() -> { ChatWindow.current(hub).pane.find.close(); return null; });
        settle(hub);
    }

    /**
     * PRP 0025: a drag with the mouse across the first words of the longest text message shown, then what a copy would give, and
     * a press elsewhere. Returns the copied words, whether the tint was drawn, and what is left after the press.
     */
    public static List<String> dragSelect(Hub hub) throws Exception {
        settle(hub);
        return fx(() -> {
            var cell = ChatWindow.current(hub).pane.view.lookupAll(".list-cell").stream().filter(n -> n instanceof MessageCell c && c.getItem() != null && c.body.isVisible() && c.getItem().text() != null)
                    .map(n -> (MessageCell) n).max(java.util.Comparator.comparingInt(c -> c.getItem().text().length())).orElseThrow();
            var flow = cell.pick.flows().getFirst();
            var b = flow.localToScene(flow.getBoundsInLocal());
            var y = b.getMinY() + 6;
            cell.pick.press(mouse(javafx.scene.input.MouseEvent.MOUSE_PRESSED, b.getMinX() + 1, y));
            cell.pick.drag(mouse(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, b.getMinX() + 60, y));
            cell.pick.release(mouse(javafx.scene.input.MouseEvent.MOUSE_RELEASED, b.getMinX() + 60, y));
            var out = new ArrayList<String>();
            out.add(cell.pick.text());
            out.add(String.valueOf(cell.pick.paint.getChildren().size()));
            out.add(cell.getItem().text());
            return out;
        });
    }

    private static javafx.scene.input.MouseEvent mouse(javafx.event.EventType<javafx.scene.input.MouseEvent> t, double x, double y) {
        return new javafx.scene.input.MouseEvent(t, x, y, x, y, javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null);
    }

    static boolean shown(Node n) {
        for (var p = n; p != null; p = p.getParent()) {
            if (!p.isVisible()) return false;
            if (p instanceof MessageCell c) return c.getItem() != null;
        }
        return true;
    }

    static Bounds scene(Node n) { return n.localToScene(n.getLayoutBounds()); }

    static <T> T fx(Callable<T> c) throws Exception {
        var task = new FutureTask<>(c);
        Platform.runLater(task);
        return task.get(20, TimeUnit.SECONDS);
    }
}
