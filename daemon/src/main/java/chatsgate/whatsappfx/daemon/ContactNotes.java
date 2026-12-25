package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.wire.PatientMove;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;

/**
 * Private notes on a person: one file per number, on this computer only, never sent anywhere. A person is found by the phone number
 * and by the hidden id, so a note made before the number was known is still there after it.
 */
public final class ContactNotes {

    private final Path file;
    private JsonObject notes;
    private boolean unreadable;

    public ContactNotes(Path file) {
        this.file = file;
    }

    /** {@code addresses}: every address known for the person, the phone number first; null ones are skipped. "" when there is no note. */
    public synchronized String of(String... addresses) {
        load();
        for (var a : addresses) if (a != null && notes.has(a)) return Json.str(notes.getAsJsonObject(a), "text");
        return "";
    }

    /** Keeps the note under the first address known and takes away one under the others. A blank text removes it. */
    public synchronized void set(String text, String... addresses) throws IOException {
        load();
        if (unreadable) throw new IOException("the notes file cannot be read, so nothing is written over it: " + file);
        var next = notes.deepCopy();
        String key = null;
        for (var a : addresses) {
            if (a == null) continue;
            if (key == null) key = a;
            next.remove(a);
        }
        if (key == null) throw new IOException("no address for this person");
        if (text != null && !text.isBlank()) {
            var n = new JsonObject();
            n.addProperty("text", text.strip());
            n.addProperty("changed", Instant.now().toString());
            next.add(key, n);
        }
        Files.createDirectories(file.getParent());
        var tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(next), StandardCharsets.UTF_8);
        PatientMove.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        notes = next;
    }

    private void load() {
        if (notes != null) return;
        notes = new JsonObject();
        if (!Files.exists(file)) return;
        try {
            notes = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            unreadable = true;
            Log.warn("contact notes not read: " + e.getMessage());
        }
    }
}
