package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.application.Platform;

import module java.base;

/** PRP 002G, 002H, 0024 in the real chats window, with made-up chats: used by {@code ChatBehaviourPreview}. */
public final class DraftShots {

    private DraftShots() {}

    public static List<String> run(Hub h, String a, String b) throws Exception {
        var failed = new ArrayList<String>();
        ChatShots.open(h, a, 1000, 640);
        fx(() -> { w(h).pane.compose.set("half a line for A"); return null; });
        go(h, b);
        check(failed, "the other chat's box is empty", fx(() -> w(h).pane.compose.outgoing()).isEmpty());
        fx(() -> { w(h).pane.compose.set("for B"); return null; });
        go(h, a);
        check(failed, "A has its own text again: " + fx(() -> w(h).pane.compose.outgoing()), "half a line for A".equals(fx(() -> w(h).pane.compose.outgoing())));
        ChatShots.close(h);
        Thread.sleep(300);
        ChatShots.open(h, a, 1000, 640);
        check(failed, "and after the window was closed: " + fx(() -> w(h).pane.compose.outgoing()), "half a line for A".equals(fx(() -> w(h).pane.compose.outgoing())));
        // the list stays at its end as the box grows
        fx(() -> { w(h).pane.view.scrollTo(w(h).pane.items.size() - 1); return null; });
        ChatShots.settle(h);
        fx(() -> { w(h).pane.compose.set("1\n2\n3\n4\n5\n6"); return null; });
        for (var i = 0; i < 3; i++) ChatShots.settle(h);
        var last = fx(() -> Flows.lastVisible(w(h).pane.view) + " of " + (w(h).pane.items.size() - 1) + ", cut by " + Math.round(cut(w(h).pane.view)));
        check(failed, "the newest message is still in view while writing: " + last, fx(() -> Flows.lastVisible(w(h).pane.view) == w(h).pane.items.size() - 1 && cut(w(h).pane.view) < 2));
        // scrolling up near the top brings the page before, and what was on screen stays
        fx(() -> { w(h).pane.end.look(); w(h).pane.view.scrollTo(2); return null; });
        ChatShots.settle(h);
        var before = fx(() -> w(h).pane.items.size());
        var top = fx(() -> w(h).pane.items.get(Flows.firstVisible(w(h).pane.view)).id());
        fx(() -> { w(h).pane.nearTop(); return null; });
        for (var i = 0; i < 40 && fx(() -> w(h).pane.items.size()).equals(before); i++) Thread.sleep(100);
        for (var i = 0; i < 2; i++) ChatShots.settle(h);
        check(failed, "older messages came: " + before + " to " + fx(() -> w(h).pane.items.size()), fx(() -> w(h).pane.items.size()) > before);
        check(failed, "the message at the top stayed there: " + top + " / " + fx(() -> w(h).pane.items.get(Flows.firstVisible(w(h).pane.view)).id()), top.equals(fx(() -> w(h).pane.items.get(Flows.firstVisible(w(h).pane.view)).id())));
        // whatever takes room or makes messages taller, the newest one stays whole in view
        fx(() -> { w(h).pane.compose.clear(); w(h).pane.end.hold(); w(h).pane.showContext("Replying to somebody"); return null; });
        end(h, failed, "a bar came");
        fx(() -> { w(h).ai.toggle(); return null; });
        end(h, failed, "the AI pane opened");
        fx(() -> { w(h).stage.setHeight(480); w(h).pane.view.setStyle("-fx-font-size: 22px;"); return null; });
        end(h, failed, "the window got lower and the messages taller");
        // but not for somebody who scrolled up
        fx(() -> { w(h).pane.end.look(); w(h).pane.view.scrollTo(40); return null; });
        ChatShots.settle(h);
        var reading = fx(() -> Flows.firstVisible(w(h).pane.view));
        fx(() -> { w(h).pane.showContext(null); return null; });
        for (var i = 0; i < 3; i++) ChatShots.settle(h);
        // the list itself shifts by a part of a row when its height changes
        check(failed, "somebody reading further up is left there: row " + reading + " then " + fx(() -> Flows.firstVisible(w(h).pane.view)), Math.abs(reading - fx(() -> Flows.firstVisible(w(h).pane.view))) <= 1);
        fx(() -> { w(h).ai.close(); w(h).stage.setHeight(640); w(h).pane.view.setStyle(""); return null; });
        ChatShots.settle(h);
        joined(h, b, failed);
        ChatShots.close(h);
        return failed;
    }

    /** The person's hidden address turns up while their chat is open and something is being written (PRP 002E). */
    static void joined(Hub h, String number, List<String> failed) throws Exception {
        go(h, number);
        fx(() -> { w(h).pane.compose.clear(); w(h).pane.compose.set("writing to Ben"); return null; });
        var rows = fx(() -> w(h).list.rows.size());
        var m = new com.google.gson.JsonObject();
        var lid = "900000000000032@lid";
        for (var p : new String[][]{{"source", "live"}, {"chat", lid}, {"sender", lid}, {"chatPn", number}, {"senderPn", number}, {"id", "viaLid"}, {"type", "text"}, {"text", "And hello from the hidden address"}, {"pushName", "Ben"}}) m.addProperty(p[0], p[1]);
        m.addProperty("fromMe", false);
        m.addProperty("isGroup", false);
        m.addProperty("ts", System.currentTimeMillis() / 1000);
        h.ingest.message(m);
        fx(() -> { w(h).live(lid); return null; });
        for (var i = 0; i < 40 && !fx(() -> lid.equals(w(h).pane.jid)); i++) Thread.sleep(100);
        for (var i = 0; i < 4; i++) ChatShots.settle(h);
        check(failed, "one row for the person: " + rows + " then " + fx(() -> w(h).list.rows.size()), rows.equals(fx(() -> w(h).list.rows.size())));
        var texts = fx(() -> w(h).pane.items.stream().map(Msg::plain).toList());
        check(failed, "both messages in the open chat: " + texts, texts.contains("Hello") && texts.contains("And hello from the hidden address"));
        check(failed, "what was being written is untouched: " + fx(() -> w(h).pane.compose.outgoing()), "writing to Ben".equals(fx(() -> w(h).pane.compose.outgoing())));
        fx(() -> { w(h).pane.compose.clear(); return null; });
    }

    static void end(Hub h, List<String> failed, String when) throws Exception {
        for (var i = 0; i < 4; i++) ChatShots.settle(h);
        var cut = fx(() -> Flows.lastVisible(w(h).pane.view) == w(h).pane.items.size() - 1 ? cut(w(h).pane.view) : 999.0);
        check(failed, "the newest message is whole in view when " + when + ": cut by " + Math.round(cut), cut < 2);
    }

    /** How much of the last row is under the lower edge. */
    static double cut(javafx.scene.control.ListView<?> v) {
        var c = Flows.flow(v).getLastVisibleCell();
        return c == null ? 999 : c.getLayoutY() + c.getHeight() - Flows.flow(v).getHeight();
    }

    static void go(Hub h, String jid) throws Exception {
        fx(() -> { w(h).goTo(jid); return null; });
        ChatShots.settle(h);
        ChatShots.settle(h);
    }

    static ChatWindow w(Hub h) { return ChatWindow.current(h); }

    static void check(List<String> failed, String what, boolean ok) {
        System.out.println((ok ? "pass  " : "FAIL  ") + what);
        if (!ok) failed.add(what);
    }

    static <T> T fx(Callable<T> c) throws Exception {
        var f = new FutureTask<T>(c);
        Platform.runLater(f);
        return f.get(30, TimeUnit.SECONDS);
    }
}
