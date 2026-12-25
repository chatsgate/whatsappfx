package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.*;
import org.junit.jupiter.api.*;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The list fills its empty space with empty cells, over 200 in a maximized window; they are to cost nothing (PRP 002R). */
class MessageCellLeakTest {

    @Test
    void emptyCellsHaveNoParts() throws Exception {
        assumeTrue(headless(), "a window is opened: only with -Pheadless");
        start();
        var hub = PreviewData.open().all().get(0);
        PreviewChats.add(hub);
        ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
        var made = new ArrayList<MessageCell>();
        fx(() -> {
            var view = ChatWindow.current(hub).pane.view;
            view.getItems().clear();
            var factory = view.getCellFactory();
            view.setCellFactory(v -> {
                var c = (MessageCell) factory.call(v);
                made.add(c);
                return c;
            });
            return null;
        });
        Thread.sleep(500);
        assertTrue(made.size() > 20, "empty cells made: " + made.size());
        assertEquals(0, made.stream().filter(c -> c.root != null).count(), "of " + made.size() + " empty cells, built");
        fx(() -> { var p = ChatWindow.current(hub).pane; p.load(p.jid); return null; });
        Thread.sleep(700);
        var shown = fx(() -> made.stream().filter(c -> c.getItem() != null).count());
        var built = made.stream().filter(c -> c.root != null).count();
        System.out.println("message cells made " + made.size() + ", built " + built + ", showing a message " + shown);
        ChatShots.close(hub);
        assertTrue(shown > 3 && built >= shown);
    }
}
