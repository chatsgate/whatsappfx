package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.Accounts;
import javafx.application.Platform;

import module java.base;

/**
 * Times the chats window on a large imported archive. WHATSAPPFX_HOME must be a scratch folder holding one (make a backup with the
 * connector's TestMakeLargeBackup, import it). Headless, with the app's own heap limit: -Xmx384m -Dglass.platform=Headless -Dprism.order=sw
 * -Djavafx.enablePreview=true.
 */
public final class ArchiveUiPerf {

    public static void main(String[] args) throws Exception {
        if (System.getenv("WHATSAPPFX_HOME") == null) throw new IllegalStateException("set WHATSAPPFX_HOME to a scratch folder");
        var t = System.nanoTime();
        var accounts = new Accounts(Config.load());
        var hub = accounts.all().get(0);
        if (!hub.archive()) throw new IllegalStateException("the first number of this home is not an archive");
        t = say("app core up (index open)", t, "");
        accounts.start();
        Thread.sleep(10_000); // a person opens the window some seconds after the app has started
        var data = new ChatData(hub);
        t = System.nanoTime();
        var n0 = data.chats().size();
        t = say("the rows of the chat list read (off the FX thread)", t, n0);
        data.close();
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        t = System.nanoTime();
        fx(() -> { ChatWindow.show(hub); return null; });
        say("  of which: making the window (FX thread)", t, "");
        var w = fx(() -> ChatWindow.current(hub));
        wait(() -> !w.list.rows.isEmpty());
        t = say("window open until the chat list is filled", t, w.list.rows.size() + " chats");
        wait(() -> !w.pane.items.isEmpty());
        t = say("first chat shown", t, w.pane.items.size() + " messages");
        layout(w);
        t = System.nanoTime();

        var worst = 0L;
        for (var i = 0; i < 40; i++) {
            var at = i * (w.list.rows.size() / 40);
            var from = System.nanoTime();
            fx(() -> { w.list.view.scrollTo(at); var r = w.stage.getScene().getRoot(); r.applyCss(); r.layout(); return null; });
            worst = Math.max(worst, System.nanoTime() - from);
        }
        t = say("40 jumps down the chat list", t, "worst " + worst / 1_000_000 + " ms, cells " + fx(() -> w.list.view.lookupAll(".list-cell").size()));

        for (var needle : new String[]{"person b12", "+1 555 003 1234", "follow up", "zzzz", ""}) {
            t = System.nanoTime();
            var n = fx(() -> { w.search.setText(needle); var r = w.stage.getScene().getRoot(); r.applyCss(); r.layout(); return w.list.shown.size(); });
            t = say("search box '" + needle + "' (FX thread)", t, n + " chats");
        }

        var big = "15550000001@s.whatsapp.net";
        t = System.nanoTime();
        fx(() -> { w.list.select(big); return null; });
        wait(() -> big.equals(w.pane.jid) && !w.pane.items.isEmpty());
        layout(w);
        t = say("open the busiest chat (30,000)", t, w.pane.items.size() + " messages");
        for (var i = 1; i <= 20; i++) {
            var had = fx(() -> w.pane.items.size());
            var from = System.nanoTime();
            fx(() -> { w.pane.older(s -> {}); return null; });
            wait(() -> w.pane.items.size() > had);
            layout(w);
            if (i == 1 || i == 20) say("older page " + i, from, fx(() -> w.pane.items.size()) + " messages");
        }
        t = System.nanoTime();
        fx(() -> { w.reload(); return null; });
        w.data.io.submit(() -> {}).get();
        t = say("F5, the list read again", t, "");
        System.gc();
        Thread.sleep(500);
        System.gc();
        var rt = Runtime.getRuntime();
        System.out.printf("%-48s %8d MB used, %d MB committed%n", "heap after all that", (rt.totalMemory() - rt.freeMemory()) >> 20, rt.totalMemory() >> 20);
        chatsgate.whatsappfx.core.IndexDb.open().shutdown();
        System.exit(0);
    }

    static long say(String what, long from, Object more) {
        var now = System.nanoTime();
        System.out.printf("%-48s %8d ms  %s%n", what, (now - from) / 1_000_000, more);
        return now;
    }

    static void layout(ChatWindow w) throws Exception {
        fx(() -> { var r = w.stage.getScene().getRoot(); r.applyCss(); r.layout(); return null; });
    }

    static void wait(Callable<Boolean> until) throws Exception {
        for (var i = 0; i < 12_000; i++) {
            if (fx(until)) return;
            Thread.sleep(10);
        }
        throw new IllegalStateException("waited two minutes");
    }

    static <T> T fx(Callable<T> c) throws Exception {
        var f = new FutureTask<>(c);
        Platform.runLater(f);
        return f.get();
    }
}
