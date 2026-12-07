package chatsgate.whatsappfx.ui.emoji;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import module java.base;

/**
 * Colour pictures of emoji (PRP 0016): one 32 px sheet of 256 colours (1.5 MB in the jar), read while the chats window opens and
 * held as its 8-bit pixels (4.4 MB) only while a chats window is open; each emoji's picture is cut from it the first time it is
 * drawn (4 KB) and kept. JavaFX draws emoji fonts in one colour, so this is how a bubble, the chat list and the picker show colour.
 */
public final class EmojiImages {

    static final int SIZE = 32, CELL = SIZE + 2;

    static CompletableFuture<EmojiImages> loading;

    final BufferedImage sheet;
    final Map<String, Image> tiles = new HashMap<>();

    EmojiImages(BufferedImage sheet) { this.sheet = sheet; }

    /** Starts reading the sheet in the background (the chats window opens). Any thread. */
    public static synchronized void preload() {
        if (loading == null) loading = CompletableFuture.supplyAsync(EmojiImages::read, r -> Thread.ofVirtual().start(r));
    }

    /** No chats window is open any more: the pixels go, and are read again next time. */
    public static synchronized void release() { loading = null; }

    static EmojiImages read() {
        try (var in = EmojiImages.class.getResourceAsStream(EmojiData.RES + "emoji-32.png")) {
            EmojiData.get();
            return new EmojiImages(ImageIO.read(in));
        } catch (Exception e) {
            chatsgate.whatsappfx.core.Log.warn("emoji: the pictures did not load, emoji stay in one colour: " + e);
            return null;
        }
    }

    /** The picture of this emoji, or null (not one the sheet has, or the sheet could not be read). FX thread. */
    public static Image of(String emoji) {
        preload();
        CompletableFuture<EmojiImages> f;
        synchronized (EmojiImages.class) { f = loading; }
        var images = f == null ? null : f.join();
        return images == null ? null : images.tile(emoji);
    }

    Image tile(String emoji) {
        var cell = EmojiData.get().cell(emoji);
        if (cell == null) return null;
        return tiles.computeIfAbsent(EmojiData.key(emoji), k -> {
            var argb = sheet.getRGB(cell[0] * CELL + 1, cell[1] * CELL + 1, SIZE, SIZE, null, 0, SIZE);
            var img = new WritableImage(SIZE, SIZE);
            img.getPixelWriter().setPixels(0, 0, SIZE, SIZE, PixelFormat.getIntArgbInstance(), argb, 0, SIZE);
            return img;
        });
    }
}
