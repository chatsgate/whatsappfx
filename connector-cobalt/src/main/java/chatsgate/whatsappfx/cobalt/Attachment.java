package chatsgate.whatsappfx.cobalt;

import com.google.gson.JsonObject;

import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URLConnection;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import static chatsgate.whatsappfx.cobalt.Messages.text;

/** The message around a file that is sent: its kind, its type, a small picture, the length of a voice note (sendmedia.go, voicenote.go). */
final class Attachment {
    private static final Set<String> KINDS = Set.of("image", "video", "audio", "voice", "document", "sticker"), WITHOUT_CAPTION = Set.of("audio", "voice", "sticker");
    private static final int BOX = 100, HEAD = 512, TAIL = 65536, RATE = 48000;
    private static final float QUALITY = 0.6f;
    private static final Map<String, String> TYPES = types("jpg image/jpeg jpeg image/jpeg png image/png gif image/gif webp image/webp mp4 video/mp4 mov video/quicktime webm video/webm "
            + "ogg audio/ogg opus audio/ogg mp3 audio/mpeg m4a audio/mp4 wav audio/wav pdf application/pdf docx application/vnd.openxmlformats-officedocument.wordprocessingml.document "
            + "xlsx application/vnd.openxmlformats-officedocument.spreadsheetml.sheet pptx application/vnd.openxmlformats-officedocument.presentationml.presentation doc application/msword "
            + "xls application/vnd.ms-excel ppt application/vnd.ms-powerpoint txt text/plain csv text/csv zip application/zip html text/html xhtml text/html json application/json md text/markdown");

    final Path file;
    final String kind, mimetype;
    final JsonObject message;

    private static Map<String, String> types(String pairs) {
        var map = new HashMap<String, String>();
        var words = pairs.split(" ");
        for (var i = 0; i < words.length; i += 2) map.put(words[i], words[i + 1]);
        return map;
    }

    Attachment(JsonObject args, JsonObject context) throws IOException {
        file = Path.of(Commands.need(args, "path"));
        if (!Files.exists(file)) throw new NoSuchFileException("no such file: " + file);
        var size = Files.size(file);
        mimetype = type(file, text(args, "mimetype"));
        var as = text(args, "as");
        if (!as.isEmpty() && !KINDS.contains(as)) throw new IllegalArgumentException("unknown --as value \"" + as + "\": use image, video, audio, voice, document or sticker");
        kind = !as.isEmpty() ? as : java.util.stream.Stream.of("image", "video", "audio").filter(each -> mimetype.startsWith(each + "/")).findFirst().orElse("document");
        if (!kind.equals("document") && size > Media.INLINE_LIMIT) {
            throw new IllegalArgumentException("%s is %.1f MB, over WhatsApp's 16 MB limit for %s — send it with --as document instead".formatted(file.getFileName(), size / 1048576.0, kind));
        }
        var caption = text(args, "caption");
        if (!caption.isEmpty() && WITHOUT_CAPTION.contains(kind)) throw new IllegalArgumentException("a " + kind + " message cannot carry a caption");
        var part = Out.of("mimetype", mimetype);
        if (context != null) part.add("contextInfo", context);
        if (!caption.isEmpty()) part.addProperty("caption", caption);
        switch (kind) {
            case "image" -> thumbnail(part);
            case "document" -> {
                var name = text(args, "filename").isEmpty() ? file.getFileName().toString() : text(args, "filename");
                part.addProperty("fileName", name);
                part.addProperty("title", name);
            }
            case "audio", "voice" -> sound(part, args);
            default -> { }
        }
        message = Out.of(holder() + "Message", part);
    }

    /** The name WhatsApp's message has for it: a voice note is a kind of audio. */
    String holder() { return kind.equals("voice") ? "audio" : kind; }

    private static String type(Path file, String chosen) throws IOException {
        if (!chosen.isEmpty()) return chosen;
        var name = file.getFileName().toString();
        var known = TYPES.get(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT));
        if (known == null) known = Files.probeContentType(file);
        if (known == null) try (var in = new BufferedInputStream(Files.newInputStream(file))) {
            known = URLConnection.guessContentTypeFromStream(in);
        }
        return known == null ? "application/octet-stream" : known;
    }

    /** Nothing here can stop a picture from being sent: one that cannot be read goes without its small copy. */
    private void thumbnail(JsonObject part) {
        try {
            var image = ImageIO.read(file.toFile());
            if (image == null) throw new IOException("not a picture Java can read");
            var scale = Math.min(1.0, (double) BOX / Math.max(image.getWidth(), image.getHeight()));
            var small = new BufferedImage(Math.max(1, (int) (image.getWidth() * scale)), Math.max(1, (int) (image.getHeight() * scale)), BufferedImage.TYPE_INT_RGB);
            var g = small.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image.getScaledInstance(small.getWidth(), small.getHeight(), Image.SCALE_AREA_AVERAGING), 0, 0, null);
            g.dispose();
            var bytes = new ByteArrayOutputStream();
            var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
            var how = writer.getDefaultWriteParam();
            how.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            how.setCompressionQuality(QUALITY);
            try (var out = new MemoryCacheImageOutputStream(bytes)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(small, null, null), how);
            } finally {
                writer.dispose();
            }
            part.addProperty("JPEGThumbnail", Base64.getEncoder().encodeToString(bytes.toByteArray()));
            part.addProperty("width", image.getWidth());
            part.addProperty("height", image.getHeight());
        } catch (IOException | RuntimeException error) {
            Out.log("thumbnail: sending without one: " + error);
        }
    }

    private void sound(JsonObject part, JsonObject args) throws IOException {
        var voice = kind.equals("voice");
        part.addProperty("PTT", voice);
        var seconds = Messages.number(args, "seconds");
        if (seconds == 0) seconds = seconds(file);
        if (seconds > 0) part.addProperty("seconds", seconds);
        if (voice && !text(args, "waveform").isEmpty()) part.addProperty("waveform", text(args, "waveform"));
        if (voice && mimetype.equals("audio/ogg")) part.addProperty("mimetype", "audio/ogg; codecs=opus");
    }

    /** The length of an Ogg Opus file in whole seconds, at least 1: where its last page ends less what is skipped at the start. 0 for any other file. */
    static long seconds(Path file) throws IOException {
        try (var in = new RandomAccessFile(file.toFile(), "r")) {
            var head = new byte[(int) Math.min(HEAD, in.length())];
            in.readFully(head);
            var start = new String(head, StandardCharsets.ISO_8859_1);
            var opus = start.indexOf("OpusHead");
            if (!start.startsWith("OggS") || opus < 0 || opus + 12 > head.length) return 0;
            var skip = Short.toUnsignedInt(ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN).getShort(opus + 10));
            var tail = new byte[(int) Math.min(TAIL, in.length())];
            in.seek(in.length() - tail.length);
            in.readFully(tail);
            var end = new String(tail, StandardCharsets.ISO_8859_1);
            for (var last = end.lastIndexOf("OggS"); last >= 0; last = end.lastIndexOf("OggS", last - 1)) {
                if (last + 14 > tail.length || tail[last + 4] != 0) continue; // sound can spell "OggS" too
                var samples = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN).getLong(last + 6) - skip;
                return samples <= 0 ? 0 : Math.max(1, (samples + RATE / 2) / RATE);
            }
            return 0;
        }
    }
}
