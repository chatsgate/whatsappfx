package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.ui.Leaks;
import javafx.event.Event;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static chatsgate.whatsappfx.ui.call.Script.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The window of a call that is over is let go, however the call ended and the window was closed (PRP 001H). Made-up talk, no sound. */
class CallWindowLeakTest {

    interface End { void of(PreviewCall c) throws Exception; }

    @BeforeAll
    static void open() throws Exception {
        assumeTrue(headless(), "windows are opened: only with -Pheadless");
        start();
        var c = Preview.call("first", CallPhase.ACTIVE, 39, true, false, 460, 720);
        c.session.hangup();
        Preview.close(c);
    }

    /** The other side hangs up, the transcript is saved, Esc closes the window. */
    @Test void savedThenEsc() throws Exception {
        closed("saved", true, c -> { c.session.hangup(); c.feed.saved = Path.of("transcript.md"); c.feed.enhancing = false; Preview.settle(c); Thread.sleep(600); esc(c); });
    }

    /** Esc while the last lines are still being bettered and one was cut off in the middle of a word. */
    @Test void escWhileSaving() throws Exception { closed("saving", true, c -> { c.session.hangup(); Preview.settle(c); esc(c); }); }

    /** The window's own close button during the call: that hangs up, and the end of the call arrives after the window is gone. */
    @Test void closeButtonInCall() throws Exception { closed("button", true, CallWindowLeakTest::closeButton); }

    /** The same before anything was said, with the level meters running. */
    @Test void closeButtonNothingSaid() throws Exception { closed("nothing", false, CallWindowLeakTest::closeButton); }

    /** Something about the call changes (mute, a device) just after the window went. */
    @Test void changeAfterClose() throws Exception { closed("change", true, c -> { fx(() -> { c.w.stage.close(); c.session.mute(true); return null; }); c.session.hangup(); }); }

    /** Nothing said: the window closes itself a few seconds after the call. */
    @Test void closesItself() throws Exception { closed("itself", false, c -> c.session.hangup()); }

    /** Corrections typed during the call still go to the transcript, saved after the window was closed; then the window is let go. */
    @Test void correctedThenClosed(@TempDir Path dir) throws Exception {
        var md = Files.writeString(dir.resolve("call.md"), "**Me** 00:09.0-00:12.0: Yes, clear now. Did you get the tickets?\n");
        var leaks = new Leaks();
        correct(leaks, dir, md);
        assertEquals(Map.of(), leaks.held());
    }

    /** Apart, so that nothing here holds the call once it is back. */
    static void correct(Leaks leaks, Path dir, Path md) throws Exception {
        var c = Preview.call("corrected", CallPhase.ACTIVE, 39, true, true, 460, 720);
        c.feed.push(c1a());
        Preview.settle(c);
        fx(() -> { leaks.watch(c.w); c.w.model.correct("L2", "Yes, clear now. Did you get both tickets?"); return null; });
        closeButton(c);
        Thread.sleep(700);
        c.feed.saved = md;
        for (var i = 0; i < 40 && !Files.exists(dir.resolve("call.corrections.json")); i++) Thread.sleep(100);
        assertTrue(Files.readString(md).contains("corrected by you: Yes, clear now. Did you get both tickets?"), Files.readString(md));
    }

    static void closed(String id, boolean talk, End end) throws Exception {
        var leaks = new Leaks();
        for (var i = 0; i < TIMES; i++) {
            var c = Preview.call(id + i, CallPhase.ACTIVE, 39, true, false, 460, 720);
            if (talk) c.feed.push(c1a());
            Preview.settle(c);
            fx(() -> { leaks.watch(c.w); leaks.watch(c.w.stage); leaks.watch(c.w.stage.getScene()); return null; });
            end.of(c);
        }
        assertEquals(Map.of(), leaks.held());
        assertEquals(Map.of(), CallWindow.OPEN);
    }

    static void esc(PreviewCall c) throws Exception { fx(() -> { CallWindowKeys.escape(c.w); return null; }); }

    static void closeButton(PreviewCall c) throws Exception {
        fx(() -> { Event.fireEvent(c.w.stage, new WindowEvent(c.w.stage, WindowEvent.WINDOW_CLOSE_REQUEST)); c.w.stage.close(); return null; });
    }
}
