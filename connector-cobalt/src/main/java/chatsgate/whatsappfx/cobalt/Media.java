package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.util.FileMoves;
import com.github.auties00.cobalt.exception.linked.WhatsAppMediaException;
import com.github.auties00.cobalt.media.MediaRetry;
import com.github.auties00.cobalt.stanza.model.Stanza;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.linked.media.MediaProvider;
import com.github.auties00.cobalt.wire.linked.message.LinkedMessageContainerSpec;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

import static chatsgate.whatsappfx.cobalt.Commands.need;
import static chatsgate.whatsappfx.cobalt.Messages.*;

/** Files of messages: fetched, put on the server, and asked for again when the server has dropped them (media.go, retry.go, sendmedia.go). */
final class Media {
    static final long INLINE_LIMIT = 16 * 1024 * 1024;
    private static final Map<String, String> ENDINGS = Map.of("image", ".jpg", "video", ".mp4", "audio", ".ogg", "sticker", ".webp");
    private static final Set<Integer> GONE = Set.of(404, 410);

    private record Asked(JsonObject message, String kind, Path out) {}

    private final Session session;
    private final Path spool;
    private final ConcurrentMap<String, Asked> asked = new ConcurrentHashMap<>();

    Media(Session session, Path spool) {
        this.session = session;
        this.spool = spool;
    }

    private static MediaProvider provider(JsonObject message) { return (MediaProvider) LinkedMessageContainerSpec.decode(Body.write(message)).content(); }

    private static String kind(JsonObject message) {
        var kind = message == null ? null : kindOf(message);
        if (kind == null) throw new IllegalArgumentException("didn't find any attachments in message");
        return kind;
    }

    private Path out(JsonObject args, String kind) {
        return text(args, "out").isEmpty() ? spool.resolve(need(args, "id") + ENDINGS.getOrDefault(kind, ".bin")) : Path.of(text(args, "out"));
    }

    JsonObject download(JsonObject args) throws Exception {
        var message = child(args, "body");
        var kind = kind(message);
        return fetch(message, kind, out(args, kind));
    }

    private JsonObject fetch(JsonObject message, String kind, Path out) throws Exception {
        var only = new JsonObject(); // the attachment alone, and by its path: the full address in a message is the older one
        var part = child(message, kind + "Message").deepCopy();
        if (!text(part, "directPath").isEmpty()) part.remove("URL");
        else if (text(part, "URL").isEmpty()) throw new IllegalArgumentException("no url present");
        only.add(kind + "Message", part);
        Files.createDirectories(out.toAbsolutePath().getParent());
        var half = Path.of(out + ".part");
        var sum = MessageDigest.getInstance("SHA-256");
        long size;
        try (var in = session.linked().downloadMedia(provider(only)); var to = new DigestOutputStream(Files.newOutputStream(half), sum)) {
            size = in.transferTo(to);
        } catch (WhatsAppMediaException | IOException error) {
            Files.deleteIfExists(half);
            if (error instanceof WhatsAppMediaException media && GONE.contains(media.httpStatusCode().orElse(0))) throw new IOException("expired: media no longer on WhatsApp servers");
            throw error;
        }
        FileMoves.move(half, out, StandardCopyOption.REPLACE_EXISTING);
        return Out.of("path", out.toString(), "size", size, "sha256", HexFormat.of().formatHex(sum.digest()), "kind", kind);
    }

    /** Asks the phone to put a file on the server again. The answer comes later, as a notice. */
    JsonObject again(JsonObject args) throws Exception {
        var message = child(args, "body");
        var kind = kind(message);
        var chat = Jid.of(need(args, "chat"));
        var sender = text(args, "sender").isEmpty() ? chat : Jid.of(text(args, "sender"));
        var id = need(args, "id");
        var out = out(args, kind);
        asked.put(id, new Asked(message, kind, out));
        session.linked().sendNodeWithNoResponse(MediaRetry.request(session.store().accountStore().jid().orElseThrow(), id, chat, yes(args, "fromMe"),
                chat.hasGroupOrCommunityServer() ? sender : null, key(message, kind)));
        return Out.of("requested", true, "out", out.toString());
    }

    private static byte[] key(JsonObject message, String kind) { return Base64.getDecoder().decode(text(child(message, kind + "Message"), "mediaKey")); }

    void answered(Stanza notice) {
        var id = notice.getAttributeAsString("id", "");
        var waits = asked.remove(id);
        if (waits == null) {
            session.out.event("mediaretry", Out.of("id", id, "status", "unexpected"));
            return;
        }
        try {
            var error = notice.getChild("error").map(each -> each.getAttributeAsInt("code", 0));
            if (error.isPresent()) throw new IOException(error.get() == 2 ? "media no longer available on phone" : "unknown media retry error (code: " + error.get() + ")");
            var answer = MediaRetry.answer(notice, key(waits.message, waits.kind));
            var path = answer.directPath().orElse("");
            if (path.isEmpty()) {
                session.out.event("mediaretry", Out.of("id", id, "status", "refused", "result", answer.result().map(Object::toString).orElse("GENERAL_ERROR")));
                return;
            }
            child(waits.message, waits.kind + "Message").addProperty("directPath", path);
            var got = fetch(waits.message, waits.kind, waits.out);
            got.addProperty("id", id);
            session.out.event("mediaready", got);
        } catch (Exception error) {
            session.out.event("mediaretry", Out.of("id", id, "status", "failed", "error", String.valueOf(error.getMessage())));
        }
    }

    /** Puts a file on the server and says in the attachment where it is and how to open it. */
    void upload(JsonObject message, String kind, Path file) throws IOException {
        var size = Files.size(file);
        if (!kind.equals("document") && size > INLINE_LIMIT) throw new IllegalArgumentException("%s is %.1f MB, over WhatsApp's 16 MB limit for %s".formatted(file.getFileName(), size / 1048576.0, kind));
        var one = provider(Out.of(kind + "Message", new JsonObject()));
        session.linked().uploadMedia(one, file);
        var part = child(message, kind + "Message");
        part.addProperty("URL", one.mediaUrl().orElseThrow());
        part.addProperty("directPath", one.mediaDirectPath().orElseThrow());
        part.addProperty("mediaKey", Base64.getEncoder().encodeToString(one.mediaKey().orElseThrow()));
        part.addProperty("fileEncSHA256", Base64.getEncoder().encodeToString(one.mediaEncryptedSha256().orElseThrow()));
        part.addProperty("fileSHA256", Base64.getEncoder().encodeToString(one.mediaSha256().orElseThrow()));
        part.addProperty("fileLength", String.valueOf(one.mediaSize().orElseThrow()));
    }
}
