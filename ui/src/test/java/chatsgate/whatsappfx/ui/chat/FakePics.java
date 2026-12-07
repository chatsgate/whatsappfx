package chatsgate.whatsappfx.ui.chat;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import module java.base;

/**
 * PRP 0019: a {@link PicSource} with no network. A photo is drawn at its full size (a sky, hills and a sun, its id on it) and written as
 * a JPEG; a sticker is one of two WebP files made for the tests. Ids starting "gone" are no longer on WhatsApp, "bad" fail, "slow" wait
 * until stopped. Counts how many are fetched at once.
 */
public final class FakePics implements PicSource {

    final Path dir;
    public volatile String stop;
    public volatile long delayMs = 150;
    public final List<String> asked = new CopyOnWriteArrayList<>();
    public final AtomicInteger now = new AtomicInteger(), most = new AtomicInteger();

    public FakePics(Path dir) throws IOException {
        this.dir = Files.createDirectories(dir);
    }

    @Override
    public Path fetch(Pic p) throws Exception {
        asked.add(p.id());
        most.accumulateAndGet(now.incrementAndGet(), Math::max);
        try {
            Thread.sleep(p.id().startsWith("slow") ? 60_000 : delayMs);
            if (p.id().startsWith("gone")) throw new PicGone();
            if (p.id().startsWith("bad")) throw new IllegalStateException("could not be downloaded (failed)");
            return "sticker".equals(p.kind()) ? sticker(p) : photo(p);
        } finally {
            now.decrementAndGet();
        }
    }

    @Override
    public String stop(String jid) {
        return stop;
    }

    Path sticker(Pic p) throws IOException {
        var name = p.id().endsWith("2") ? "sticker-lossy.webp" : "sticker.webp";
        var f = dir.resolve(p.id() + ".webp");
        try (var in = FakePics.class.getResourceAsStream(name)) { Files.copy(in, f, StandardCopyOption.REPLACE_EXISTING); }
        return f;
    }

    Path photo(Pic p) throws IOException {
        var w = p.w() > 0 ? p.w() : 1200;
        var h = p.h() > 0 ? p.h() : 800;
        var img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        var hue = Math.floorMod(p.id().hashCode(), 360) / 360f;
        g.setPaint(new GradientPaint(0, 0, Color.getHSBColor(hue, 0.35f, 1f), 0, h, Color.getHSBColor(hue, 0.6f, 0.85f)));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(255, 214, 90));
        g.fillOval(w * 2 / 3, h / 8, w / 6, w / 6);
        g.setColor(Color.getHSBColor((hue + 0.3f) % 1, 0.5f, 0.45f));
        var hills = new java.awt.Polygon();
        hills.addPoint(0, h);
        for (var x = 0; x <= w; x += Math.max(1, w / 60)) hills.addPoint(x, (int) (h * 0.62 + h * 0.08 * Math.sin(x / (w / 7.0))));
        hills.addPoint(w, h);
        g.fillPolygon(hills);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(Math.max(2, w / 200f)));
        g.setFont(g.getFont().deriveFont(java.awt.Font.BOLD, h / 9f));
        g.drawString(p.id(), w / 20, h - h / 12);
        g.dispose();
        var f = dir.resolve(p.id() + ".jpg");
        ImageIO.write(img, "jpg", f.toFile());
        return f;
    }
}
