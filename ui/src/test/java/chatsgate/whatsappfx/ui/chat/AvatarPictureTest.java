package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.PreviewData;
import chatsgate.whatsappfx.wire.Paths2;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.*;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A picture saved on disk is what an avatar shows, over its initials. No connector here. */
class AvatarPictureTest {

    static Hub hub;

    @BeforeAll
    static void open() throws Exception {
        assumeTrue(headless(), "a scene is drawn: only with -Pheadless");
        start();
        hub = PreviewData.open().all().get(0);
    }

    @Test
    void savedPictureIsDrawn() throws Exception {
        var dir = Files.createDirectories(Paths2.account(hub.account).resolve("avatars"));
        var green = new BufferedImage(96, 96, BufferedImage.TYPE_INT_RGB);
        var g = green.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(0, 0, 96, 96);
        g.dispose();
        ImageIO.write(green, "jpg", dir.resolve("123_lid.1.jpg").toFile());
        var pictures = new Pictures(hub);
        var avatar = fx(() -> {
            var a = new Avatar(46, pictures).set("Corner Bakery", "123@lid", false);
            new Scene(new StackPane(a), 46, 46);
            return a;
        });
        Thread.sleep(2000);
        assertGreen(avatar);
        // WhatsApp is slow: the request for this chat is still waiting its turn when the picture is let go to make room
        var release = new CountDownLatch(1);
        pictures.worker.submit(() -> { release.await(); return null; });
        fx(() -> { pictures.checked.clear(); return null; }); // an hour on: it is asked about again
        fx(() -> avatar.set("Corner Bakery", "123@lid", false));
        fx(() -> { pictures.images.clear(); return null; });
        fx(() -> avatar.set("Corner Bakery", "123@lid", false)); // the row is drawn again
        Thread.sleep(2000);
        assertGreen(avatar);
        release.countDown();
    }

    private static void assertGreen(Avatar a) throws Exception {
        var seen = fx(() -> a.getScene().snapshot(null).getPixelReader().getColor(23, 23));
        assertTrue(seen.getGreen() > 0.8 && seen.getRed() < 0.2, "the middle of the avatar is " + seen);
    }
}
