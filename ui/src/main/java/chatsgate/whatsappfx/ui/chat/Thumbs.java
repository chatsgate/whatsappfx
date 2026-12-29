package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;
import chatsgate.whatsappfx.daemon.memory.FreeMemory;
import chatsgate.whatsappfx.daemon.memory.HeapWatch;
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

    /** Decoded pictures kept, all windows together: some 40 of a bubble's size. */
    static final long KEEP_BYTES = 24L << 20;
    /** A larger WebP is not drawn: its preview stays and it opens in its own app. A sticker is a quarter of a million. */
    static final long WEBP_MOST = 4L << 20;
    /** How many were decoded since the start: a test counts them. */
    static final AtomicInteger DECODED = new AtomicInteger();
    static final ExecutorService DECODE = Executors.newFixedThreadPool(2, Thread.ofVirtual().name("wa-thumbs-", 0).factory());
    /** FX thread only. */
    static final Kept<Image> KEPT = new Kept<>(KEEP_BYTES, i -> (long) (i.getWidth() * i.getHeight() * 4));

    static {
        FreeMemory.CACHES.add(Thumbs::releaseNow);
        HeapWatch.FACTS.add(() -> "pictures: " + KEPT.map.size() + " kept (" + (KEPT.bytes >> 20) + " MB), " + DECODED + " decoded since the start");
    }

    /** For the clean-up, on its own thread: the pictures are gone when it returns, so the collection after it finds them. */
    private static void releaseNow() {
        if (Platform.isFxApplicationThread()) { release(); return; }
        var done = new CountDownLatch(1);
        Platform.runLater(() -> { release(); done.countDown(); });
        try { done.await(500, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private Thumbs() {}

    /**
     * {@code then} gets the picture on the FX thread, at once when it is kept, else when decoded; never when it cannot be read, or when
     * {@code wanted} (asked on another thread, just before the work) says that nobody looks any more. FX thread.
     */
    static void load(String file, int w, int h, BooleanSupplier wanted, Consumer<Image> then) {
        var key = file + "@" + w + "x" + h;
        var have = KEPT.get(key);
        if (have != null) { then.accept(have); return; }
        DECODE.submit(() -> {
            if (!wanted.getAsBoolean()) return;
            var img = decode(Path.of(file), w, h);
            if (img != null) Platform.runLater(() -> { KEPT.put(key, img); then.accept(img); });
        });
    }

    /** The window closed: what is kept goes, so idle trim gets the memory back. FX thread. */
    static void release() {
        KEPT.clear();
    }

    /** The picture fitted inside w x h (ratio kept), or null when the file cannot be read. Any thread. */
    static Image decode(Path f, int w, int h) {
        DECODED.incrementAndGet();
        try {
            if (webp(f)) return webp(f, w, h);
            if (Heavy.is(f, w, h)) return fx(Heavy.still(f, w, h), w, h);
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
            // the library builds the whole frame however small it is asked for: 9 million pixels ran out of 128 MB
            if ((long) reader.getWidth(0) * reader.getHeight(0) > WEBP_MOST) return null;
            src = reader.read(0);
        } finally {
            reader.dispose();
        }
        return fx(src, w, h);
    }

    /** Fitted inside w x h, never larger than it is. */
    private static Image fx(BufferedImage src, int w, int h) {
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
