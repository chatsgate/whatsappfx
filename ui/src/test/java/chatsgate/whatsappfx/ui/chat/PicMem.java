package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.*;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;

/** Memory of a chat full of photos: scrolled through, albums, the viewer paged fast, everything closed (PRP 002R). Made-up pictures in a scratch home; with {@code -Ddump=<file>} a heap dump at two points. */
public final class PicMem {

    static final int FILES = 60;
    static volatile long peak;

    public static void main(String[] a) throws Exception {
        start();
        var hub = PreviewData.open().all().get(0);
        PreviewChats.add(hub);
        var dir = Files.createDirectories(Path.of(System.getenv("WHATSAPPFX_HOME"), "photos"));
        for (var i = 0; i < FILES; i++) photo(dir.resolve("p" + i + ".jpg"), i);
        ChatShots.open(hub, PreviewChats.TRIP, 1400, 860);
        var w = fx(() -> ChatWindow.current(hub));
        var watch = Thread.ofPlatform().daemon().start(() -> { while (true) { var r = Runtime.getRuntime(); peak = Math.max(peak, r.totalMemory() - r.freeMemory()); LockSupport.parkNanos(20_000_000); } });
        report("window open");
        var singles = IntStream.range(0, FILES).mapToObj(i -> msg(dir, i, List.of())).toList();
        fx(() -> { w.pane.items.setAll(singles); return null; });
        through(w);
        report("60 photos scrolled");
        var albums = IntStream.range(0, 15).mapToObj(i -> msg(dir, i, IntStream.range(0, 3).mapToObj(k -> msg(dir, (i * 3 + k) % FILES, List.of())).toList())).toList();
        fx(() -> { w.pane.items.setAll(albums); return null; });
        through(w);
        report("15 albums of 3 scrolled");
        fx(() -> { w.pane.items.setAll(singles); w.pane.view.scrollTo(0); PhotoViewer.show(w, singles.getFirst()); return null; });
        Thread.sleep(1500);
        report("viewer, one photo");
        for (var i = 0; i < 14; i++) { fx(() -> { PhotoViewer.open.go(1); return null; }); Thread.sleep(90); }
        Thread.sleep(200);
        System.out.println("  while paging fast, in use up to " + (peak >> 20) + " MB");
        Thread.sleep(5000);
        report("viewer, paged by 14");
        dump("viewer");
        fx(() -> { PhotoViewer.open.stage.close(); return null; });
        report("viewer closed");
        ChatShots.close(hub);
        Thread.sleep(1500);
        report("window closed");
        dump("closed");
        System.exit(0);
    }

    static void through(ChatWindow w) throws Exception {
        fx(() -> { w.pane.end.look(); w.pane.view.scrollTo(0); return null; });
        for (var i = 0; i < 90; i++) { fx(() -> { w.pane.view.pixels(160); return null; }); Thread.sleep(50); }
        Thread.sleep(1500);
    }

    static Msg msg(Path dir, int i, List<Msg> album) {
        return new Msg().id("p" + i + (album.isEmpty() ? "" : "a")).ts(1_790_000_000L + i * 60L).text("").who("Meera").album(album)
                .pic(new Pic().kind("image").w(3000).h(2250).id("p" + i).chat(PreviewChats.TRIP).file(dir.resolve("p" + i + ".jpg").toString()));
    }

    static void photo(Path to, int seed) throws Exception {
        if (Files.exists(to)) return;
        if (seed >= 4) { Files.copy(to.resolveSibling("p" + seed % 4 + ".jpg"), to); return; }
        var b = new java.awt.image.BufferedImage(3000, 2250, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = b.createGraphics();
        g.setPaint(new java.awt.GradientPaint(0, 0, java.awt.Color.getHSBColor(seed / 4f, 0.6f, 0.9f), 3000, 2250, java.awt.Color.DARK_GRAY));
        g.fillRect(0, 0, 3000, 2250);
        g.dispose();
        javax.imageio.ImageIO.write(b, "jpg", to.toFile());
    }

    static void report(String at) throws Exception {
        System.gc();
        Thread.sleep(600);
        System.gc();
        var r = Runtime.getRuntime();
        System.out.printf("PIC %-26s in use %3d MB, held %3d, peak before %3d; %s%n", at, r.totalMemory() - r.freeMemory() >> 20, r.totalMemory() >> 20, peak >> 20, ScrollMem.outside());
        peak = 0;
    }

    static void dump(String at) throws Exception {
        var to = System.getProperty("dump");
        if (to != null) java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(to + "-" + at + ".hprof", true);
    }
}
