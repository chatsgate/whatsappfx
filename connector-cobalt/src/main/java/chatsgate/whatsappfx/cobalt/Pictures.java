package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.util.FileMoves;
import com.github.auties00.cobalt.stanza.model.*;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.time.*;

import static chatsgate.whatsappfx.cobalt.Messages.*;

/** Profile pictures and group icons: one at a time with a pause between, kept as <name>.<picture id>.jpg, so an unchanged one costs one small question (profilepic.go). */
final class Pictures {
    private static final long GAP_MS = 400;
    private static final Duration NONE_FOR = Duration.ofHours(24), LIMIT = Duration.ofSeconds(30);
    private static final int MAX = 2 << 20;

    private final Session session;
    private final Path folder;
    private long last;

    Pictures(Session session, Path spool) {
        this.session = session;
        this.folder = spool.toAbsolutePath().getParent().resolve("avatars");
    }

    private static String name(String jid) { return jid.replaceAll("[:/\\\\@]", "_"); }

    /** The picture in the size WhatsApp keeps it, for looking at it large: asked each time, kept beside the small one as <jid>-full.jpg. */
    private JsonObject full(Jid jid, String base) throws Exception {
        var phone = pn(session.store(), jid);
        var answer = ask(phone.isEmpty() ? jid : Jid.of(phone), "", "image");
        var picture = answer.getChild("picture").orElse(null);
        var url = picture == null ? "" : picture.getAttributeAsString("url", "");
        if ("error".equals(answer.getAttributeAsString("type", "")) || url.isEmpty()) return Out.of("path", "", "none", "notset");
        var out = folder.resolve(base + "-full.jpg");
        fetch(url, out);
        return Out.of("path", out.toString(), "id", picture.getAttributeAsString("id", ""));
    }

    JsonObject get(JsonObject args) throws Exception {
        var jid = Jid.of(Commands.need(args, "jid"));
        Files.createDirectories(folder);
        var base = name(text(args, "jid"));
        if (yes(args, "full")) return full(jid, base);
        var none = folder.resolve(base + ".none");
        if (!yes(args, "force") && Files.exists(none) && Files.getLastModifiedTime(none).toInstant().isAfter(Instant.now().minus(NONE_FOR))) return Out.of("path", "", "none", Files.readString(none));
        Path have = null;
        try (var found = Files.newDirectoryStream(folder, base + ".*.jpg")) {
            for (var each : found) have = each;
        }
        var id = have == null ? "" : have.getFileName().toString().substring(base.length() + 1).replaceFirst("\\.jpg$", "");
        var phone = pn(session.store(), jid); // WhatsApp answers for the number
        var answer = ask(phone.isEmpty() ? jid : Jid.of(phone), id, "preview");
        if ("error".equals(answer.getAttributeAsString("type", ""))) {
            var error = answer.getChild("error").orElse(answer);
            return switch (error.getAttributeAsInt("code", 0)) {
                case 401 -> none(none, have, "hidden");
                case 404 -> none(none, have, "notset");
                default -> throw new IOException("info query returned status " + error.getAttributeAsString("code", "?") + ": " + error.getAttributeAsString("text", ""));
            };
        }
        var picture = answer.getChild("picture").orElse(null);
        var status = picture == null ? 0 : picture.getAttributeAsInt("status", 0);
        if (status == 204) return none(none, have, "notset");
        Files.deleteIfExists(none);
        if (picture == null || status == 304) {
            if (have == null) throw new IOException("picture unchanged but none cached");
            Files.setLastModifiedTime(have, FileTime.from(Instant.now()));
            return Out.of("path", have.toString(), "id", id);
        }
        var now = picture.getAttributeAsString("id", "");
        var out = folder.resolve(base + "." + name(now) + ".jpg");
        fetch(picture.getAttributeAsString("url", ""), out);
        if (have != null && !have.equals(out)) Files.deleteIfExists(have);
        return Out.of("path", out.toString(), "id", now);
    }

    private synchronized Stanza ask(Jid whom, String have, String size) throws InterruptedException {
        var wait = last + GAP_MS - System.currentTimeMillis();
        if (wait > 0) Thread.sleep(wait);
        last = System.currentTimeMillis();
        var picture = new StanzaBuilder().description("picture").attribute("query", "url").attribute("type", size).attribute("id", have, !have.isEmpty());
        session.store().chatStore().findChatByJid(session.store().contactStore().findLidByPhone(whom).orElse(whom)).flatMap(chat -> chat.tcToken())
                .ifPresent(token -> picture.content(new StanzaBuilder().description("tctoken").content(token).build()));
        var answer = session.linked().sendNode(new StanzaBuilder().description("iq").attribute("xmlns", "w:profile:picture").attribute("type", "get").attribute("to", Jid.of("s.whatsapp.net"))
                .attribute("target", whom).content(picture.build()));
        if (answer == null) throw new IllegalStateException("the connection was closed before an answer came");
        return answer;
    }

    private static JsonObject none(Path none, Path have, String kind) throws IOException {
        if (have != null) Files.deleteIfExists(have);
        Files.writeString(none, kind);
        return Out.of("path", "", "none", kind);
    }

    private static void fetch(String url, Path out) throws IOException, InterruptedException {
        try (var client = HttpClient.newBuilder().connectTimeout(LIMIT).build()) {
            var answer = client.send(HttpRequest.newBuilder(URI.create(url)).timeout(LIMIT).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var in = answer.body()) {
                if (answer.statusCode() != 200) throw new IOException("picture download: " + answer.statusCode());
                var half = Path.of(out + ".part");
                Files.write(half, in.readNBytes(MAX));
                FileMoves.move(half, out, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}
