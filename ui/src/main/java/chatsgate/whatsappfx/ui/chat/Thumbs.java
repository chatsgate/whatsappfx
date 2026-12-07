package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;
import javafx.application.Platform;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import javax.imageio.stream.FileImageInputStream;

import module java.base;

/**
 * Pictures from files for the bubbles (PRP 0019), decoded at the size they are drawn rather than at their own size, two at a time off
 * the FX thread; the last few are kept so a cell scrolled back into view does not decode again. JavaFX reads JPEG, PNG, GIF and BMP;
 * WebP (every sticker, some photos) is read by TwelveMonkeys' pure-Java decoder.
 */
final class Thumbs {

    static final int KEEP = 32;
    private static final ExecutorService DECODE = Executors.newFixedThreadPool(2, Thread.ofVirtual().name("wa-thumbs-", 0).factory());
    /** FX thread only; oldest first. */
    private static final LinkedHashMap<String, Image> KEPT = new LinkedHashMap<>();

    private Thumbs() {}

    /** {@code then} gets the picture on the FX thread, at once when it is kept, else when decoded; never when it cannot be read. FX thread. */
    static void load(String file, int w, int h, Consumer<Image> then) {
        var key = file + "@" + w + "x" + h;
        var have = KEPT.remove(key);
        if (have != null) { KEPT.put(key, have); then.accept(have); return; }
        DECODE.submit(() -> {
            var img = decode(Path.of(file), w, h);
            if (img != null) Platform.runLater(() -> { keep(key, img); then.accept(img); });
        });
    }

    /** The window closed: what is kept goes, so idle trim gets the memory back. FX thread. */
    static void release() {
        KEPT.clear();
    }

    private static void keep(String key, Image img) {
        KEPT.put(key, img);
        while (KEPT.size() > KEEP) KEPT.remove(KEPT.keySet().iterator().next());
    }

    /** The picture fitted inside w x h (ratio kept), or null when the file cannot be read. Any thread. */
    static Image decode(Path f, int w, int h) {
        try {
            if (webp(f)) return webp(f, w, h);
            var img = new Image(f.toUri().toString(), w, h, true, true, false);
            return img.isError() || img.getWidth() <= 0 ? null : img;
        } catch (Exception | LinkageError e) {
            Log.warn("picture not drawn (" + f.getFileName() + "): " + e);
            return null;
        }
    }

    /** RIFF....WEBP at the start, whatever the file is called. */
    static boolean webp(Path f) throws IOException {
        try (var in = Files.newInputStream(f)) {
            var head = in.readNBytes(12);
            return head.length == 12 && new String(head, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                    && new String(head, 8, 4, StandardCharsets.US_ASCII).equals("WEBP");
        }
    }

    static Image webp(Path f, int w, int h) throws IOException {
        var reader = new WebPImageReaderSpi().createReaderInstance(null);
        BufferedImage src;
        try (var in = new FileImageInputStream(f.toFile())) {
            reader.setInput(in);
            src = reader.read(0);
        } finally {
            reader.dispose();
        }
        var scale = Math.min(1.0, Math.min(w / (double) src.getWidth(), h / (double) src.getHeight()));
        var tw = Math.max(1, (int) Math.round(src.getWidth() * scale));
        var th = Math.max(1, (int) Math.round(src.getHeight() * scale));
        var out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
        var g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, tw, th, null);
        g.dispose();
        var fx = new WritableImage(tw, th);
        fx.getPixelWriter().setPixels(0, 0, tw, th, PixelFormat.getIntArgbInstance(), ((DataBufferInt) out.getRaster().getDataBuffer()).getData(), 0, tw);
        return fx;
    }
}
