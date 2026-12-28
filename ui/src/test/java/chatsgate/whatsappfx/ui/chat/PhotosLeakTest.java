package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.memory.FreeMemory;
import chatsgate.whatsappfx.ui.*;
import org.junit.jupiter.api.*;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Photos may not fill the memory (PRP 002R): what is only passed over is not decoded, what is kept has a limit in bytes, a closed window holds none. */
class PhotosLeakTest {

    @Test
    void photosPassedOverCostNothing() throws Exception {
        assumeTrue(headless(), "a window is opened: only with -Pheadless");
        start();
        var hub = PreviewData.open().all().get(0);
        PreviewChats.add(hub);
        var dir = Files.createDirectories(Path.of(System.getenv("WHATSAPPFX_HOME"), "photos"));
        for (var i = 0; i < 40; i++) PicMem.photo(dir.resolve("p" + i + ".jpg"), i);
        ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
        var held = new Leaks();
        var n = look(hub, dir, held); // the window is a variable of that method only: here it would hold itself
        ChatShots.close(hub);
        assertEquals(Map.of(), held.held());
        System.out.println("decoded for 40 thrown past: " + n[0] + ", for 30 turned past: " + n[1]);
        assertTrue(n[0] <= 12, "decoded while thrown past: " + n[0]);
        assertTrue(n[1] <= 5, "decoded while turning: " + n[1]);
    }

    static int[] look(chatsgate.whatsappfx.daemon.Hub hub, Path dir, Leaks held) throws Exception {
        var w = fx(() -> ChatWindow.current(hub));
        var singles = IntStream.range(0, 40).mapToObj(i -> PicMem.msg(dir, i, List.of())).toList();

        // thrown from the first to the last: those in between are asked for and gone again before their turn
        var from = Thumbs.DECODED.get();
        fx(() -> { w.pane.items.setAll(singles); w.pane.end.look(); w.pane.view.scrollTo(0); return null; });
        // both decoders wait meanwhile, so the count does not hang on how fast this machine is
        var go = new CountDownLatch(1);
        for (var i = 0; i < 2; i++) Thumbs.DECODE.submit(() -> { go.await(); return null; });
        Thread.sleep(1000);
        from = Thumbs.DECODED.get();
        fx(() -> { for (var i = 0; i < 40; i++) { w.pane.view.layout(); w.pane.view.pixels(240); } return null; });
        go.countDown();
        Thread.sleep(3000);
        var thrown = Thumbs.DECODED.get() - from;
        assertNotNull(fx(() -> cells(w).findFirst().orElseThrow().attach.picView.getImage()), "the photos stopped at are drawn");

        var albums = IntStream.range(0, 13).mapToObj(i -> PicMem.msg(dir, i, singles.subList(i * 3, i * 3 + 3))).toList();
        fx(() -> { w.pane.items.setAll(albums); w.pane.view.scrollTo(0); return null; });
        for (var i = 0; i < 30; i++) { fx(() -> { w.pane.view.pixels(150); return null; }); Thread.sleep(40); }
        assertTrue(fx(() -> Thumbs.KEPT.bytes) <= Thumbs.KEEP_BYTES);

        // an arrow key held down in the viewer
        fx(() -> { w.pane.items.setAll(singles); PhotoViewer.show(w, singles.getFirst()); return null; });
        Thread.sleep(1500);
        from = Thumbs.DECODED.get();
        for (var i = 0; i < 30; i++) { fx(() -> { PhotoViewer.open.go(1); return null; }); Thread.sleep(35); }
        Thread.sleep(2500);
        var paged = Thumbs.DECODED.get() - from;
        assertNotNull(fx(() -> PhotoViewer.open.view.getImage()), "the photo stopped at is drawn");
        fx(() -> { PhotoViewer.open.stage.close(); return null; });

        assertFalse(FreeMemory.CACHES.isEmpty(), "the clean-up has something to let go");
        fx(() -> { cells(w).forEach(c -> held.watch(c.attach)); return null; });
        return new int[]{thrown, paged};
    }

    static Stream<MessageCell> cells(ChatWindow w) {
        return w.pane.view.lookupAll(".list-cell").stream().filter(n -> n instanceof MessageCell c && c.getItem() != null).map(n -> (MessageCell) n);
    }
}
