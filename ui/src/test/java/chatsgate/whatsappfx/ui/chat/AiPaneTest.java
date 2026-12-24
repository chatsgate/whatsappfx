package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.ai.*;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.*;
import chatsgate.whatsappfx.wire.Os;
import com.sun.net.httpserver.HttpServer;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.input.*;
import org.junit.jupiter.api.*;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The AI pane in a real chats window (headless), over made-up chats and a stand-in provider on this computer, with an invented key. */
class AiPaneTest {

    static final String ASHA = PreviewData.person("15550100001");
    static Hub hub;
    static HttpServer server;
    static final List<String> asked = new CopyOnWriteArrayList<>();
    static volatile long delayMs;
    static volatile int status;

    @BeforeAll static void up() throws Exception {
        assumeTrue(headless() && Os.WINDOWS, "windows are opened: only with -Pheadless; the key store of a Mac is the real one");
        start();
        hub = PreviewData.open().all().get(0);
        PreviewChats.add(hub);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", x -> {
            asked.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try { Thread.sleep(delayMs); } catch (InterruptedException e) { return; }
            var out = ("{\"choices\":[{\"message\":{\"content\":\"Draft " + asked.size() + "\"}}]}").getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(status, out.length);
            x.getResponseBody().write(out);
            x.close();
        });
        server.start();
    }

    @AfterAll static void down() { if (server != null) server.stop(0); }

    @BeforeEach void fresh() throws Exception {
        asked.clear();
        delayMs = 0;
        status = 200;
        hub.config.aiProvider("other");
        hub.config.aiAddress("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
        hub.config.aiModel("other", "test-model");
        hub.config.aiAgreed(AiTarget.of(hub.config).agreement(), true);
        assertNull(AiKeys.put(AiProvider.OTHER, "invented"));
        ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
        fx(() -> { ai().toggle(); ai().v.answer.setSelected(true); ai().v.draft.clear(); ai().v.prompt.clear(); return null; });
    }

    @AfterEach void shut() throws Exception { ChatShots.close(hub); }

    static AiPane ai() { return ChatWindow.current(hub).ai; }

    static void until(Callable<Boolean> c) throws Exception {
        for (var i = 0; i < 100; i++) { if (fx(c)) return; Thread.sleep(50); }
        fail("waited in vain; the pane says: " + fx(() -> ai().v.said.getText()));
    }

    static void press(Node n, KeyCode c) { Event.fireEvent(n, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", c, false, false, false, false)); }

    static int shownInChat() throws Exception { return fx(() -> ChatWindow.current(hub).pane.items.size()); }

    @Test void answerForMeThenAPersonSends() throws Exception {
        var before = shownInChat();
        fx(() -> { press(ai().v.go, KeyCode.ENTER); return null; });
        until(() -> ai().v.draft.getText().equals("Draft 1"));
        Thread.sleep(500);
        assertEquals(before, shownInChat(), "a draft alone sends nothing");
        assertTrue(asked.getFirst().contains("Person 1") && asked.getFirst().contains("Train leaves at 9:40"));
        for (var name : List.of("Meera", "Ravi", "Weekend trip", "1555010", "invented")) assertFalse(asked.getFirst().contains(name), name);
        fx(() -> { ai().v.draft.setText("Draft 1, changed by me"); ai().v.send.fire(); return null; });
        // there is no connector here: the send fails as the reply box's would, and the text comes back to the pane
        assertEquals("Draft 1, changed by me", fx(() -> ChatWindow.current(hub).pane.items.getLast().text()));
        until(() -> ai().v.draft.getText().equals("Draft 1, changed by me"));
        assertTrue(fx(() -> ChatWindow.current(hub).status.getText()).startsWith("NOT sent"));
        assertEquals("", fx(() -> ChatWindow.current(hub).pane.compose.outgoing()));
    }

    @Test void writeWithMeAndChangeIt() throws Exception {
        fx(() -> { ai().v.write.setSelected(true); ai().v.prompt.setText("Say yes"); press(ai().v.prompt, KeyCode.ENTER); return null; });
        until(() -> ai().v.draft.getText().equals("Draft 1"));
        fx(() -> { ai().v.draft.setText("My own words"); ai().v.prompt.setText("Warmer"); press(ai().v.prompt, KeyCode.ENTER); return null; });
        until(() -> ai().v.draft.getText().equals("Draft 2"));
        assertTrue(asked.get(0).contains("Say yes") && asked.get(1).contains("Warmer") && asked.get(1).contains("My own words"));
        fx(() -> { ai().v.undo.fire(); return null; });
        assertEquals("My own words", fx(() -> ai().v.draft.getText()));
        fx(() -> { ai().v.put.fire(); return null; });
        assertEquals("My own words", fx(() -> ChatWindow.current(hub).pane.compose.outgoing()));
        fx(() -> { ChatWindow.current(hub).pane.compose.clear(); return null; });
    }

    @Test void askedOncePerProvider() throws Exception {
        hub.config.aiAgreed(AiTarget.of(hub.config).agreement(), false);
        fx(() -> { ai().v.go.requestFocus(); press(ai().v.go, KeyCode.ENTER); return null; });
        assertTrue(fx(() -> ai().v.askBox.isVisible() && ai().v.ask.getText().startsWith("The last 20 messages of this chat go to 127.0.0.1") && ai().v.no.isFocused()));
        fx(() -> { press(ai().v.no, KeyCode.ENTER); return null; });
        Thread.sleep(300);
        assertEquals(0, asked.size(), "no means nothing goes out");
        fx(() -> { ai().v.go.fire(); ai().v.yes.fire(); return null; });
        until(() -> ai().v.draft.getText().equals("Draft 1"));
        fx(() -> { ai().v.go.fire(); return null; });
        until(() -> ai().v.draft.getText().equals("Draft 2"));
        assertFalse(fx(() -> ai().v.askBox.isVisible()));
    }

    @Test void stopAndErrorsKeepTheDraft() throws Exception {
        delayMs = 1500;
        fx(() -> { ai().v.draft.setText("Mine"); ai().v.go.requestFocus(); ai().v.go.fire(); return null; });
        until(() -> asked.size() == 1);
        assertTrue(fx(() -> ai().v.stop.isVisible() && ai().v.send.isDisabled()));
        fx(() -> { press(ai().v.stop, KeyCode.ESCAPE); return null; });
        assertEquals("Stopped.", fx(() -> ai().v.said.getText()));
        assertTrue(fx(() -> ai().open()), "the first Esc only stops");
        Thread.sleep(1800);
        assertEquals("Mine", fx(() -> ai().v.draft.getText()));
        delayMs = 0;
        status = 401;
        fx(() -> { ai().v.go.fire(); return null; });
        until(() -> ai().v.said.getText().contains("did not accept the key"));
        assertEquals("Mine", fx(() -> ai().v.draft.getText()));
        fx(() -> { ai().v.draft.requestFocus(); press(ai().v.draft, KeyCode.ESCAPE); return null; });
        assertFalse(fx(() -> ai().open()));
    }

    @Test void eachChatKeepsItsOwn() throws Exception {
        delayMs = 1000;
        fx(() -> { ai().v.draft.setText("For the trip"); ai().v.go.fire(); return null; });
        until(() -> asked.size() == 1);
        fx(() -> { ChatWindow.current(hub).list.select(ASHA); return null; });
        assertEquals("", fx(() -> ai().v.draft.getText()));
        Thread.sleep(1300);
        assertEquals("", fx(() -> ai().v.draft.getText()), "the answer for the other chat never lands here");
        fx(() -> { ai().v.draft.setText("For Asha"); ChatWindow.current(hub).list.select(PreviewChats.TRIP); return null; });
        assertEquals("For the trip", fx(() -> ai().v.draft.getText()));
        fx(() -> { ChatWindow.current(hub).list.select(ASHA); return null; });
        assertEquals("For Asha", fx(() -> ai().v.draft.getText()));
        fx(() -> { ai().v.draft.clear(); return null; });
    }

    @Test void offWithoutAKey() throws Exception {
        AiKeys.remove(AiProvider.OTHER);
        fx(() -> { ai().refresh(); return null; });
        assertTrue(fx(() -> ai().v.setupBox.isVisible() && !ai().v.work.isVisible()));
        fx(() -> { ai().go(); return null; });
        Thread.sleep(300);
        assertEquals(0, asked.size());
    }

    @Test void tabGoesOnAndTheNarrowPaneGivesTheChatBack() throws Exception {
        fx(() -> { ai().v.draft.setText("x"); ai().v.draft.requestFocus(); press(ai().v.draft, KeyCode.TAB); return null; });
        assertTrue(fx(() -> ai().v.send.isFocused() && ai().v.draft.getText().equals("x")));
        ChatShots.size(hub, 780, 700);
        assertTrue(fx(() -> ai().dock.covers.get() && ai().open()));
        fx(() -> { ChatWindow.current(hub).write(); return null; });
        until(() -> !ai().open());
    }

    /** A request still under way when the window closes is ended and holds nothing. */
    @Test void closedWhileWriting() throws Exception {
        delayMs = 60_000;
        ChatShots.close(hub);
        ChatWindowLeakTest.hub = hub;
        ChatWindowLeakTest.closed(w -> { if (!w.ai.open()) w.ai.toggle(); w.ai.v.go.fire(); }, 150);
        assertTrue(asked.size() > Leaks.TIMES / 2, "requests under way: " + asked.size());
        ChatShots.open(hub, PreviewChats.TRIP, 1180, 860);
    }
}
