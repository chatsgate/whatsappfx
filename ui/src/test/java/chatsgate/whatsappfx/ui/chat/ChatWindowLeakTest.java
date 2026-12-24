package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.Leaks;
import chatsgate.whatsappfx.ui.PreviewChats;
import chatsgate.whatsappfx.ui.PreviewData;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.input.*;
import org.junit.jupiter.api.*;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A closed chats window is let go, whatever was done in it before (PRP 001H). Made-up chats in a scratch home, no connector. */
class ChatWindowLeakTest {

    interface Use { void in(ChatWindow w) throws Exception; }

    static Hub hub;

    @BeforeAll
    static void open() throws Exception {
        assumeTrue(headless(), "windows are opened: only with -Pheadless");
        start();
        hub = PreviewData.open().all().get(0);
        PreviewChats.add(hub);
        ChatShots.open(hub, PreviewChats.TRIP, 1180, 860); // the first of all, with everything that is made once
        ChatShots.close(hub);
    }

    @Test void read() throws Exception { closed(w -> { }); }

    @Test void closedAtOnce() throws Exception {
        var leaks = new Leaks();
        for (var i = 0; i < TIMES; i++) {
            fx(() -> { ChatWindow.show(hub); watch(leaks, ChatWindow.current(hub)); return null; });
            Thread.sleep(20 * (i % 5));
            ChatShots.close(hub);
        }
        assertEquals(Map.of(), leaks.held());
    }

    @Test void written() throws Exception {
        closed(w -> { w.pane.compose.set("Some *words* not sent"); w.pane.compose.focus(); });
    }

    @Test void wordsSelected() throws Exception { closed(w -> drag(w)); }

    @Test void menuShown() throws Exception { closed(w -> w.chatMenu(w.pane.tools)); }

    @Test void menuShownAndLeft() throws Exception {
        closed(w -> { w.chatMenu(w.pane.tools); javafx.stage.Window.getWindows().stream().filter(x -> x instanceof javafx.scene.control.ContextMenu).toList().forEach(javafx.stage.Window::hide); });
    }

    @Test void emojiPanel() throws Exception { closed(w -> w.pane.toggleEmoji()); }

    @Test void searched() throws Exception { closed(w -> { w.search.setText("Meera"); w.pane.find.show(); w.pane.find.field.setText("clock"); }); }

    @Test void groupCardOpen() throws Exception { closed(w -> w.contactInfo()); }

    @Test void groupCardClosedFirst() throws Exception {
        closed(w -> { w.contactInfo(); javafx.stage.Window.getWindows().stream().filter(x -> x instanceof javafx.stage.Stage s && s.getOwner() == w.stage).toList().forEach(javafx.stage.Window::hide); });
    }

    /** With a source that answers at once: the app's own waits up to three minutes for a download, and holds the window as long. */
    @Test void photoOpen() throws Exception {
        closed(w -> {
            w.pane.show.source(new PicSource() {
                @Override public Path fetch(Pic p) throws Exception { throw new PicGone(); }
                @Override public String stop(String jid) { return null; }
            });
            PhotoViewer.show(w, w.pane.items.stream().filter(m -> m.pic() != null).findFirst().orElseThrow());
        });
    }

    @Test void aiPaneOpen() throws Exception { closed(w -> { w.ai.toggle(); w.ai.v.draft.setText("A draft not sent"); w.ai.v.draft.requestFocus(); }); }

    @Test void messageArrives()
 throws Exception { closed(w -> w.live(PreviewChats.TRIP)); }

    /** Closed while the tooltip under the pointer is shown. */
    @Test void tooltip() throws Exception {
        var shown = new AtomicInteger();
        var leaks = new Leaks();
        for (var i = 0; i < TIMES; i++) {
            ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
            fx(() -> { var w = ChatWindow.current(hub); watch(leaks, w); return null; });
            for (var k = 0; k < 60 && !fx(ChatWindowLeakTest::tooltipShown); k++) {
                if (k % 20 == 0) fx(() -> { hover(ChatWindow.current(hub).pane.tools.getChildren().getLast()); return null; });
                Thread.sleep(100);
            }
            if (fx(ChatWindowLeakTest::tooltipShown)) shown.incrementAndGet();
            ChatShots.close(hub);
        }
        assertTrue(shown.get() > TIMES / 2, "tooltips shown: " + shown.get()); // now and then the made-up pointer raises none
        assertEquals(Map.of(), leaks.held());
    }

    static boolean tooltipShown() { return javafx.stage.Window.getWindows().stream().anyMatch(w -> w instanceof javafx.scene.control.Tooltip); }

    /** Escape in the search box closes the window from inside its own key event, as a person does it. */
    @Test void escape() throws Exception {
        var leaks = new Leaks();
        for (var i = 0; i < TIMES; i++) {
            ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
            fx(() -> { var w = ChatWindow.current(hub); watch(leaks, w); w.pane.compose.focus(); return null; });
            for (var k = 0; k < 4; k++) fx(() -> { var w = ChatWindow.current(hub); if (w != null) press(w, KeyCode.ESCAPE); return null; });
            if (fx(() -> ChatWindow.current(hub)) != null) ChatShots.close(hub);
        }
        assertEquals(Map.of(), leaks.held());
    }

    static void closed(Use use) throws Exception { closed(use, 60); }

    static void closed(Use use, long waitMs) throws Exception {
        var leaks = new Leaks();
        for (var i = 0; i < TIMES; i++) {
            ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
            fx(() -> { var w = ChatWindow.current(hub); watch(leaks, w); use.in(w); return null; });
            Thread.sleep(waitMs);
            ChatShots.close(hub);
        }
        assertEquals(Map.of(), leaks.held());
    }

    static void watch(Leaks leaks, ChatWindow w) {
        leaks.watch(w);
        leaks.watch(w.stage);
        leaks.watch(w.stage.getScene());
        leaks.watch(w.pane);
    }

    static void press(ChatWindow w, KeyCode c) {
        var scene = w.stage.getScene();
        var to = scene.getFocusOwner() == null ? scene.getRoot() : scene.getFocusOwner();
        Event.fireEvent(to, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", c, false, false, false, false));
    }

    static void hover(Node n) {
        var b = n.localToScene(n.getBoundsInLocal());
        for (var type : List.of(MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_MOVED)) Event.fireEvent(n, mouse(type, b.getCenterX(), b.getCenterY(), false));
    }

    static void drag(ChatWindow w) {
        var cell = w.pane.view.lookupAll(".list-cell").stream().filter(n -> n instanceof MessageCell c && c.getItem() != null && c.body.isVisible() && c.getItem().text() != null)
                .map(n -> (MessageCell) n).max(Comparator.comparingInt(c -> c.getItem().text().length())).orElseThrow();
        var f = cell.pick.flows().getFirst();
        var b = f.localToScene(f.getBoundsInLocal());
        cell.pick.press(mouse(MouseEvent.MOUSE_PRESSED, b.getMinX() + 1, b.getMinY() + 6, true));
        cell.pick.drag(mouse(MouseEvent.MOUSE_DRAGGED, b.getMinX() + 60, b.getMinY() + 6, true));
        cell.pick.release(mouse(MouseEvent.MOUSE_RELEASED, b.getMinX() + 60, b.getMinY() + 6, true));
    }

    static MouseEvent mouse(EventType<MouseEvent> t, double x, double y, boolean down) {
        return new MouseEvent(t, x, y, x, y, down ? MouseButton.PRIMARY : MouseButton.NONE, 1, false, false, false, false, down, false, false, true, false, false, null);
    }
}
