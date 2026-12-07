package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import com.google.gson.JsonObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;

/**
 * PRP 0019: made-up chats full of pictures for {@link PicturesPreview}, as the connector would journal them: photos with WhatsApp's
 * small thumbnail and no file, stickers (no thumbnail), a video, one photo over the size limit, two photos far enough back that only
 * F8 (older messages) loads them. Ids say what the fake fetcher does: "gone" no longer on WhatsApp, "bad" fails, "slow" waits.
 */
final class PicturesData {

    static final String PHOTOS = person("15550100011"), SLOW = person("15550100012"), ALWAYS = person("15550100013");

    private PicturesData() {}

    static void add(Hub h) throws Exception {
        var t = LocalDate.now().atTime(7, 0).atZone(ZoneId.systemDefault()).toEpochSecond();
        chat(h, PHOTOS, "Nila", 0, t + 150);
        for (var i = 0; i < 112; i++) {
            var ts = t - 20_000 + i * 60L;
            if (i == 5 || i == 10) media(h, PHOTOS, "old" + (i / 5), false, ts, "image", 1200, 800, 210_000, i == 5 ? "From last spring" : null);
            else PreviewChats.say(h, PHOTOS, "n" + i, i % 3 == 0, i % 3 == 0 ? null : PHOTOS, ts, "Note " + i + " about the plans", null);
        }
        PreviewChats.say(h, PHOTOS, "p0", false, PHOTOS, t, "Pictures from the trip", null);
        media(h, PHOTOS, "a1", false, t + 60, "image", 1200, 800, 240_000, "The lake this morning");
        media(h, PHOTOS, "a2", false, t + 70, "image", 800, 1200, 230_000, null);
        media(h, PHOTOS, "s1", false, t + 80, "sticker", 512, 512, 3_564, null);
        media(h, PHOTOS, "s2", true, t + 90, "sticker", 512, 512, 1_826, null);
        media(h, PHOTOS, "gone1", false, t + 100, "image", 1200, 900, 190_000, "An old one");
        media(h, PHOTOS, "bad1", false, t + 110, "image", 1000, 1000, 200_000, null);
        media(h, PHOTOS, "big1", false, t + 120, "image", 4000, 3000, 60L * 1024 * 1024, "A very large scan");
        media(h, PHOTOS, "v1", false, t + 130, "video", 1280, 720, 4_000_000, "The waterfall");
        PreviewChats.say(h, PHOTOS, "p1", true, null, t + 140, "Lovely! Here is mine", null);
        media(h, PHOTOS, "a3", true, t + 150, "image", 1200, 800, 250_000, "From the top");

        chat(h, SLOW, "Omar", 0, t + 400);
        PreviewChats.say(h, SLOW, "o0", false, SLOW, t + 300, "Six photos of the hall", null);
        for (var i = 1; i <= 6; i++) media(h, SLOW, "slow" + i, false, t + 300 + i * 10L, "image", 1200, 800, 220_000, null);

        chat(h, ALWAYS, "Priya", 0, t + 500);
        PreviewChats.say(h, ALWAYS, "r0", false, ALWAYS, t + 470, "The garden", null);
        for (var i = 1; i <= 3; i++) media(h, ALWAYS, "g" + i, false, t + 470 + i * 10L, "image", 1200, 800, 200_000, null);
    }

    /** A photo, sticker or video message; photos and videos carry a small JPEG thumbnail, stickers none (as WhatsApp sends them). */
    static void media(Hub h, String chat, String id, boolean mine, long ts, String kind, int w, int hgt, long size, String caption) throws Exception {
        var inner = new JsonObject();
        if (caption != null) inner.addProperty("caption", caption);
        if (!kind.equals("sticker")) inner.addProperty("JPEGThumbnail", thumb(id, w, hgt));
        inner.addProperty("width", w);
        inner.addProperty("height", hgt);
        var body = new JsonObject();
        body.add(kind + "Message", inner);
        var media = new JsonObject();
        media.addProperty("kind", kind);
        media.addProperty("mimetype", switch (kind) { case "sticker" -> "image/webp"; case "video" -> "video/mp4"; default -> "image/jpeg"; });
        media.addProperty("size", size);
        PreviewChats.put(h, chat, id, mine, mine ? null : chat, ts, "media", caption == null ? "" : caption, body, media);
    }

    /** About 64 px on the long side, blurry as WhatsApp's are: a sky and a hill in this picture's own colour. */
    static String thumb(String id, int w, int h) throws Exception {
        var tw = w >= h ? 64 : 64 * w / h;
        var th = w >= h ? 64 * h / w : 64;
        var img = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        var hue = Math.floorMod(id.hashCode(), 360) / 360f;
        for (var y = 0; y < th; y++)
            for (var x = 0; x < tw; x++)
                img.setRGB(x, y, y > th * 0.62 + th * 0.08 * Math.sin(x / (tw / 7.0)) ? java.awt.Color.getHSBColor((hue + 0.3f) % 1, 0.5f, 0.45f).getRGB()
                        : java.awt.Color.getHSBColor(hue, 0.35f + 0.25f * y / th, 1f - 0.15f * y / th).getRGB());
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", bytes);
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }
}
