package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.*;
import javafx.animation.AnimationTimer;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.input.ScrollEvent;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;

/**
 * Memory and processor time of the chat list and the conversation, before and after scrolling (PRP 002V). A scratch WHATSAPPFX_HOME;
 * {@code fill} writes the made-up chats once, a later run measures. Uses only what every version of the lists has.
 */
public final class ScrollMem {

    static final com.sun.management.OperatingSystemMXBean OS = (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();

    public static void main(String[] a) throws Exception {
        start();
        var hub = PreviewData.open().all().get(0);
        if (a.length > 0) { ScrollData.add(hub, 400, 900); System.out.println("filled"); System.exit(0); }
        fx(() -> { ChatWindow.show(hub, ScrollData.LONG); ChatWindow.current(hub).stage.setMaximized(true); return null; });
        var w = fx(() -> ChatWindow.current(hub));
        for (var i = 0; i < 200 && !fx(() -> w.pane.items.size() > 20 && w.list.rows.size() > 300); i++) Thread.sleep(50);
        for (var more = true; more; ) { // the whole chat, so every run scrolls the same
            var said = new CompletableFuture<String>();
            fx(() -> { w.pane.older(said::complete); return null; });
            more = !said.get(10, TimeUnit.SECONDS).startsWith("no older");
        }
        fx(() -> { w.pane.view.scrollTo(700); return null; });
        System.out.println("messages " + fx(() -> w.pane.items.size()) + ", chats " + fx(() -> w.list.shown.size()) + ", window " + fx(() -> w.stage.getWidth() + " x " + w.stage.getHeight()) + ", drawn by " + com.sun.prism.GraphicsPipeline.getPipeline().getClass().getSimpleName());
        report("open", w);
        shot(w, "open");
        for (var warm = 0; warm < 2; warm++) { scroll("(warming up)", w.list.view, 40, warm == 0 ? -160 : 160); scroll("(warming up)", w.pane.view, 60, warm == 0 ? 120 : -120); }
        scroll("chat list", w.list.view, 100, -160);
        scroll("chat list back", w.list.view, 100, 160);
        report("after chat list", w);
        scroll("messages up", w.pane.view, 180, 120);
        fx(() -> { w.pane.view.scrollTo(300); return null; });
        shot(w, "up");
        scroll("messages down", w.pane.view, 180, -120);
        report("after messages", w);
        if (Boolean.getBoolean("histo")) System.out.println(java.lang.management.ManagementFactory.getPlatformMBeanServer().invoke(new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"),
                "gcClassHistogram", new Object[]{new String[0]}, new String[]{String[].class.getName()}));
        System.exit(0);
    }

    /** With {@code -Dshots=<folder/name>}: the window as a picture, to lay two versions over each other. */
    static void shot(ChatWindow w, String at) throws Exception {
        var to = System.getProperty("shots");
        if (to == null) return;
        Thread.sleep(500);
        var img = fx(() -> w.stage.getScene().snapshot(null));
        var b = new java.awt.image.BufferedImage((int) img.getWidth(), (int) img.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (var y = 0; y < b.getHeight(); y++) for (var x = 0; x < b.getWidth(); x++) b.setRGB(x, y, img.getPixelReader().getArgb(x, y));
        javax.imageio.ImageIO.write(b, "png", new File(to + "-" + at + ".png"));
    }

    /** One turn of the wheel a frame, as a person's hand would send it; the time the FX thread needs for a frame and the processor time of all threads. */
    static void scroll(String what, Node view, int frames, double by) throws Exception {
        var cpu = OS.getProcessCpuTime();
        var from = System.nanoTime();
        var bytes = threadBytes();
        var fxCpu = threadCpu();
        var jit = java.lang.management.ManagementFactory.getCompilationMXBean().getTotalCompilationTime();
        var gaps = new ArrayList<Long>();
        var done = new CountDownLatch(1);
        fx(() -> {
            new AnimationTimer() {
                int n;
                Node at;
                long last;
                @Override public void handle(long now) {
                    if (last != 0) gaps.add(now - last);
                    last = now;
                    if (n++ == frames) { stop(); done.countDown(); return; }
                    // looked up only when the row has gone: the search itself would count as the list's work
                    if (at == null || at.getScene() == null || !at.isVisible()) at = view.lookupAll(".list-cell").stream().filter(Node::isVisible).findFirst().orElse(view);
                    Event.fireEvent(at, new ScrollEvent(ScrollEvent.SCROLL, 50, 5, 50, 5, false, false, false, false, false, false, 0, by, 0, by,
                            ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
                }
            }.start();
            return null;
        });
        done.await(60, TimeUnit.SECONDS);
        gaps.sort(null);
        System.out.printf("SCROLL %-16s %5.1f ms processor a frame (FX thread %.1f, compiling %.1f), %4d KB made a frame, frame gap median %.1f ms, 95%% %.1f, worst %.0f, whole %.1f s%n", what,
                (OS.getProcessCpuTime() - cpu) / 1e6 / frames, (threadCpu() - fxCpu) / 1e6 / frames,
                (double) (java.lang.management.ManagementFactory.getCompilationMXBean().getTotalCompilationTime() - jit) / frames, (threadBytes() - bytes) / 1024 / frames, gaps.get(gaps.size() / 2) / 1e6, gaps.get(gaps.size() * 95 / 100) / 1e6, gaps.getLast() / 1e6, (System.nanoTime() - from) / 1e9);
    }

    static long threadCpu() throws Exception { return fx(() -> java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime()); }

    static long threadBytes() throws Exception {
        return fx(() -> ((com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes());
    }

    static void report(String at, ChatWindow w) throws Exception {
        Thread.sleep(1200);
        System.gc();
        Thread.sleep(400);
        System.gc();
        var rt = Runtime.getRuntime();
        var used = (rt.totalMemory() - rt.freeMemory()) / 1048576.0;
        System.out.printf("MEM %-16s heap used %.1f MB, committed %d MB; %s; chat list %s; messages %s%n", at, used, rt.totalMemory() >> 20, outside(), fx(() -> count(w.list.view)), fx(() -> count(w.pane.view)));
    }

    /** Private memory and the graphics memory Windows counts for this process. */
    static String outside() throws Exception {
        var pid = ProcessHandle.current().pid();
        var ps = "$p=(Get-Process -Id " + pid + ").PrivateMemorySize64; $g=(Get-Counter '\\GPU Process Memory(pid_" + pid + "_*)\\Dedicated Usage','\\GPU Process Memory(pid_" + pid + "_*)\\Shared Usage' -ErrorAction SilentlyContinue).CounterSamples;"
                + "$d=($g|?{$_.Path -like '*dedicated*'}|measure CookedValue -Sum).Sum; $s=($g|?{$_.Path -like '*shared*'}|measure CookedValue -Sum).Sum; 'private {0:n1} MB, graphics own {1:n1} MB, graphics shared {2:n1} MB' -f ($p/1MB),($d/1MB),($s/1MB)";
        var pr = new ProcessBuilder("powershell", "-NoProfile", "-Command", ps).redirectErrorStream(true).start();
        return new String(pr.getInputStream().readAllBytes()).strip();
    }

    static String count(Node view) {
        var cells = view.lookupAll(".list-cell");
        return cells.size() + " rows made (" + cells.stream().filter(Node::isVisible).count() + " visible), " + nodes(view) + " nodes";
    }

    static int nodes(Node n) { return 1 + (n instanceof Parent p ? p.getChildrenUnmodifiable().stream().mapToInt(ScrollMem::nodes).sum() : 0); }
}
