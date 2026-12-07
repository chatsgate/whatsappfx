package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import javafx.application.Platform;

import javax.imageio.ImageIO;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import module java.base;

/**
 * The preview's tools: a call window on a hand-moved call with a scripted feed, run on the FX thread, checked, and saved as a
 * picture with a drawn title bar on top (the real one is the system's), so the privacy dot in the title can be seen too.
 */
final class Preview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final String ACCENT = "#21c063";
    static final int T0 = 18 * 3600 + 41 * 60 + 58;
    static Path out;

    private Preview() {}

    /** A window of {@code w} x {@code h} on a call {@code secondsIn} seconds after it became active (0: not active yet). */
    static PreviewCall call(String id, CallPhase phase, double secondsIn, boolean transcribing, boolean edit, double w, double h) throws Exception {
        return call(id, phase, secondsIn, transcribing, edit, w, h, false);
    }

    static PreviewCall call(String id, CallPhase phase, double secondsIn, boolean transcribing, boolean edit, double w, double h, boolean video) throws Exception {
        var c = new PreviewCall();
        var now = System.currentTimeMillis();
        c.session = new PreviewSession(id, phase, secondsIn > 0 ? now - Math.round(secondsIn * 1000) : 0, video);
        c.feed = new ScriptedFeed(transcribing);
        c.audio = new PreviewAudio();
        var setup = new CallSetup("Asha", ACCENT).feeds(c.feed::attach).audio(c.audio).edit(edit);
        c.w = fx(() -> {
            var x = CallWindow.open(setup, c.session);
            x.ctx.zone = zoneFor(c.session.activeSince > 0 ? c.session.activeSince : now);
            x.stage.setWidth(w);
            x.stage.setHeight(h);
            return x;
        });
        settle(c);
        return c;
    }

    /** A zone in which the call's first second reads 18:41:58, as in the sketch. */
    static ZoneId zoneFor(long zeroMs) {
        var actual = Math.floorMod(zeroMs / 1000, 86_400);
        var off = T0 - actual;
        if (off > 43_200) off -= 86_400;
        if (off < -43_200) off += 86_400;
        return ZoneOffset.ofTotalSeconds((int) off);
    }

    /** Moves the call on by {@code seconds}: it became active that much earlier, and the clock still reads 18:41:58 at its start. */
    static void advance(PreviewCall c, double seconds) throws Exception {
        c.session.activeSince -= Math.round(seconds * 1000);
        fx(() -> { c.w.ctx.zone = zoneFor(c.session.activeSince); return null; });
    }

    static void settle(PreviewCall c) throws Exception {
        Thread.sleep(120);
        fx(() -> { c.w.refresh(); c.w.draw(); return null; });
        Thread.sleep(80);
        fx(() -> { c.w.stage.getScene().getRoot().applyCss(); c.w.stage.getScene().getRoot().layout(); return null; });
    }

    static void close(PreviewCall c) throws Exception { fx(() -> { c.w.stage.close(); return null; }); }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) FAILED.add(what);
    }

    static <T> T fx(Callable<T> c) throws Exception {
        var task = new FutureTask<>(c);
        Platform.runLater(task);
        return task.get(20, TimeUnit.SECONDS);
    }

    static void shot(PreviewCall c, String name) throws Exception {
        settle(c);
        var img = fx(() -> c.w.stage.getScene().snapshot(null));
        var title = fx(() -> c.w.stage.getTitle());
        var width = (int) img.getWidth();
        var height = (int) img.getHeight();
        var bar = 32;
        var b = new BufferedImage(width, height + bar, BufferedImage.TYPE_INT_ARGB);
        var g = b.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(0x1a5734));
        g.fillRect(0, 0, width, bar);
        g.setColor(new java.awt.Color(0x21c063));
        g.fillRoundRect(10, 8, 16, 16, 5, 5);
        g.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        g.setColor(java.awt.Color.WHITE);
        var t = title.startsWith("● ") ? title.substring(2) : title;
        var x = 34;
        if (title.startsWith("● ")) {
            g.setColor(new java.awt.Color(0xff4d6d));
            g.fillOval(x, 12, 8, 8);
            x += 14;
            g.setColor(java.awt.Color.WHITE);
        }
        g.drawString(t, x, 20);
        g.drawString("—   ☐   ✕", width - 92, 20);
        var px = img.getPixelReader();
        for (var y = 0; y < height; y++) for (var i = 0; i < width; i++) b.setRGB(i, y + bar, px.getArgb(i, y));
        g.dispose();
        ImageIO.write(b, "png", out.resolve(name + ".png").toFile());
        System.out.println("      picture " + name + ".png");
    }
}
