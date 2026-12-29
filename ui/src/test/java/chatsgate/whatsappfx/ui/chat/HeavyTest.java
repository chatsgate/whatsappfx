package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import module java.base;
import java.awt.image.BufferedImage;
import javax.imageio.*;
import javax.imageio.metadata.IIOMetadata;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A large moving GIF or PNG costs little memory to draw (PRP 002R). */
class HeavyTest {

    @TempDir Path dir;

    @Test
    void whichAreHeavy() throws Exception {
        assertTrue(Heavy.is(gif("large", 1500, 40), 375, 375));
        assertFalse(Heavy.is(gif("small", 100, 12), 375, 375), "a small one goes on moving");
        assertFalse(Heavy.is(gif("one", 1500, 1), 375, 375), "one frame does not move");
        assertTrue(Heavy.is(png(3000), 375, 375));
        assertFalse(Heavy.is(png(800), 375, 375));
        var jpg = dir.resolve("a.jpg");
        ImageIO.write(new BufferedImage(3000, 3000, BufferedImage.TYPE_INT_RGB), "jpg", jpg.toFile());
        assertFalse(Heavy.is(jpg, 375, 375));
    }

    @Test
    void drawnWithLittleMemory() throws Exception {
        assumeTrue(headless(), "needs JavaFX: only with -Pheadless");
        start();
        for (var f : List.of(gif("large", 1500, 40), png(3000))) {
            Thumbs.decode(f, 375, 375); // what is loaded once does not count
            var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            var from = threads.getCurrentThreadAllocatedBytes();
            var img = Thumbs.decode(f, 375, 375);
            var mb = (threads.getCurrentThreadAllocatedBytes() - from) >> 20;
            System.out.println("HEAVY " + f.getFileName() + ": " + mb + " MB to draw");
            assertEquals(375, img.getWidth());
            assertTrue(img.getPixelReader().getColor(20, 20).getRed() > 0.8, "the picture itself");
            assertTrue(mb < 30, f.getFileName() + " took " + mb + " MB");
        }
    }

    /** Nothing here writes WebP, so the large one, 3000 pixels square, is a file of its own. */
    @Test
    void aLargeWebpIsLeftToItsOwnApp() throws Exception {
        assumeTrue(headless(), "needs JavaFX: only with -Pheadless");
        start();
        var webp = dir.resolve("large.webp");
        try (var in = HeavyTest.class.getResourceAsStream("/large.webp")) { Files.copy(in, webp); }
        assertNull(Thumbs.decode(webp, 375, 375));
    }

    Path png(int side) throws IOException {
        var f = dir.resolve(side + ".png");
        ImageIO.write(red(side, 0), "png", f.toFile());
        return f;
    }

    Path gif(String name, int side, int frames) throws IOException {
        var f = dir.resolve(name + ".gif");
        var w = ImageIO.getImageWritersByFormatName("gif").next();
        try (var out = ImageIO.createImageOutputStream(f.toFile())) {
            w.setOutput(out);
            w.prepareWriteSequence(null);
            for (var i = 0; i < frames; i++) w.writeToSequence(new IIOImage(red(side, i), null, (IIOMetadata) null), null);
            w.endWriteSequence();
        }
        w.dispose();
        return f;
    }

    static BufferedImage red(int side, int i) {
        var b = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        var g = b.createGraphics();
        g.setColor(java.awt.Color.RED);
        g.fillRect(0, 0, side, side);
        g.setColor(java.awt.Color.BLUE);
        g.fillRect(side / 2 + i, side / 2, 20, 20);
        g.dispose();
        return b;
    }
}
