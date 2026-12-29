package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.*;
import org.junit.jupiter.api.*;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** JavaFX's list filled its empty space with over 200 empty cells and held rows long gone (PRP 002R, 002V): ours makes those on screen and a few more. */
class MessageCellLeakTest {

    @Test
    void onlyTheRowsOnScreen() throws Exception {
        assumeTrue(headless(), "a window is opened: only with -Pheadless");
        start();
        var hub = PreviewData.open().all().get(0);
        PreviewChats.add(hub);
        ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
        for (var round = 0; round < 3; round++) {
            fx(() -> { ChatWindow.current(hub).pane.items.clear(); return null; });
            Thread.sleep(200);
            assertTrue(rows(hub) <= Rows.SPARE, "rows for an empty chat: " + rows(hub));
            fx(() -> { var p = ChatWindow.current(hub).pane; p.load(p.jid); return null; });
            Thread.sleep(500);
        }
        var shown = fx(() -> { var v = ChatWindow.current(hub).pane.view; return v.lastVisible() - v.firstVisible() + 1; });
        var made = rows(hub);
        ChatShots.close(hub);
        assertTrue(shown > 3 && made <= shown + Rows.SPARE, "rows made " + made + ", on screen " + shown);
    }

    static int rows(chatsgate.whatsappfx.daemon.Hub hub) throws Exception { return fx(() -> ChatWindow.current(hub).pane.view.lookupAll(".list-cell").size()); }
}
