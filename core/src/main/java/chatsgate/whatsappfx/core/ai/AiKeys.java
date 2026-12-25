package chatsgate.whatsappfx.core.ai;

import chatsgate.whatsappfx.wire.PatientMove;
import chatsgate.whatsappfx.core.KeyStore;
import chatsgate.whatsappfx.core.google.Secrets;
import chatsgate.whatsappfx.wire.Os;
import chatsgate.whatsappfx.wire.Paths2;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import module java.base;

/**
 * The person's keys for {@link AiProvider}s, each sealed as the app's other small secrets are ({@link Secrets}): under the session
 * key, which Windows' data protection or the Mac's Keychain holds. {@code ai_keys.json} has only the sealed text. A system without
 * such a store gets no key at all ({@link #unsafe}). No key is ever part of a log line or an exception's text.
 */
public final class AiKeys {

    private AiKeys() {}

    static Path file() { return Paths2.home().resolve("ai_keys.json"); }

    /** Why a key cannot be kept safely on this system, or null when it can. */
    public static String unsafe() {
        return unsafe(Os.WINDOWS || Os.MAC, KeyStore.protection());
    }

    static String unsafe(boolean hasStore, String protection) {
        return hasStore && !"plain".equals(protection) ? null : "This system has no protected place for a key that the app can use, so no key can be entered and AI replies stay off.";
    }

    public static synchronized boolean has(AiProvider p) {
        return unsafe() == null && read().has(p.id);
    }

    /** Keeps the key; the answer says what is wrong with it, or null. */
    public static synchronized String put(AiProvider p, String key) {
        var why = unsafe();
        if (why != null) return why;
        var k = key == null ? "" : key.strip();
        if (k.isEmpty()) return "No key was entered.";
        if (!k.chars().allMatch(c -> c > 32 && c < 127)) return "This does not look like a key: it has spaces or unusual characters in it.";
        var all = read();
        all.addProperty(p.id, Secrets.seal(k));
        return write(all);
    }

    public static synchronized String remove(AiProvider p) {
        var all = read();
        return all.remove(p.id) == null ? null : write(all);
    }

    /** The key itself, for the request being made; null when there is none or it cannot be opened (the session key changed). */
    static synchronized String open(AiProvider p) {
        if (!has(p)) return null;
        try {
            return Secrets.open(read().get(p.id).getAsString());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static JsonObject read() {
        try {
            return Files.exists(file()) ? JsonParser.parseString(Files.readString(file())).getAsJsonObject() : new JsonObject();
        } catch (IOException | RuntimeException e) {
            return new JsonObject();
        }
    }

    private static String write(JsonObject all) {
        try {
            Files.createDirectories(file().getParent());
            var tmp = file().resolveSibling("ai_keys.json.tmp");
            Files.writeString(tmp, all.toString());
            try {
                Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException ignored) { }
            PatientMove.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return null;
        } catch (IOException e) {
            return "The key could not be saved in the app's folder.";
        }
    }
}
