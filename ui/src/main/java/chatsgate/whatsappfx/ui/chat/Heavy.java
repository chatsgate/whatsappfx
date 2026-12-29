package chatsgate.whatsappfx.ui.chat;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;

/**
 * Pictures JavaFX would fill the memory with (PRP 002R): of an animated GIF it unpacks every frame at once, one of 1500 pixels square
 * took 300 MB, and a PNG it unpacks whole before making it small. Such a GIF is drawn as its first frame (a small one goes on moving), such a PNG is read
 * in steps.
 */
final class Heavy {

    /** Of a moving GIF: all frames at the size drawn, and all frames at their own size, which pass through the memory while it is read. */
    static final long FRAMES_KEPT = 4L << 20, FRAMES_READ = 48L << 20;
    static final long PNG_WHOLE = 16L << 20;

    private Heavy() {}

    static boolean is(Path f, int w, int h) throws IOException {
        try (var in = new FileImageInputStream(f.toFile())) {
            var reader = reader(in);
            if (reader == null) return false;
            try {
                var own = 4L * reader.getWidth(0) * reader.getHeight(0);
                if (reader.getFormatName().equalsIgnoreCase("png")) return own > PNG_WHOLE;
                if (!reader.getFormatName().equalsIgnoreCase("gif")) return false;
                var frames = reader.getNumImages(true);
                return frames > 1 && (frames * Math.min(own, 4L * w * h) > FRAMES_KEPT || frames * own > FRAMES_READ);
            } finally {
                reader.dispose();
            }
        }
    }

    /** The first frame, at least twice as large as it is drawn when the picture has that much. */
    static BufferedImage still(Path f, int w, int h) throws IOException {
        try (var in = new FileImageInputStream(f.toFile())) {
            var reader = reader(in);
            try {
                var step = (int) Math.max(1, Math.min(reader.getWidth(0) / (2.0 * w), reader.getHeight(0) / (2.0 * h)));
                var how = reader.getDefaultReadParam();
                how.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, how);
            } finally {
                reader.dispose();
            }
        }
    }

    private static ImageReader reader(FileImageInputStream in) throws IOException {
        // only these two are looked at: a JPEG is made small while it is read, and is most of what comes
        in.mark();
        var first = in.read();
        in.reset();
        if (first != 'G' && first != 0x89) return null;
        var all = ImageIO.getImageReaders(in);
        if (!all.hasNext()) return null;
        var reader = all.next();
        reader.setInput(in);
        return reader;
    }
}
