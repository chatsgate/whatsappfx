package chatsgate.whatsappfx.android;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** An invented backup must be told line by line as the reader in Go told it (up to 0.3.16); the app's own import test reads the same lines. */
class AndroidBackupTest {
    private static final List<String> FILES = List.of("Media/WhatsApp Business Images/IMG-20251206-WA0001.jpg", "Media/WhatsApp Business Voice Notes/202549/PTT-20251206-WA0002.opus",
            "Media/WhatsApp Business Documents/Sent/DOC-20251206-WA0003.pdf", "Media/WhatsApp Business Stickers/STK-20251206-WA0005.webp"); // the video of A8 is not there; the document lost its name to Drive's added extension

    @TempDir
    Path dir;

    private List<JsonObject> read(String since) throws IOException {
        Files.createDirectories(dir.resolve("db"));
        try (var in = AndroidBackupTest.class.getResourceAsStream("/android/msgstore.db")) {
            Files.copy(in, dir.resolve("db/msgstore.db"), StandardCopyOption.REPLACE_EXISTING);
        }
        for (var each : FILES) {
            Files.createDirectories(dir.resolve(each).getParent());
            Files.writeString(dir.resolve(each), "stub");
        }
        var told = new ArrayList<JsonObject>();
        AndroidBackup.read(dir.toString(), since, "+1 555-010-0009", told::add);
        return told;
    }

    /** As the app takes it: numbers by their value, the parts of a line in any order, the media folder by its name. */
    private static Object plain(JsonElement value) {
        return switch (value) {
            case JsonObject object -> object.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, each -> plain(each.getValue()), (a, _) -> a, TreeMap::new));
            case JsonArray array -> array.asList().stream().map(AndroidBackupTest::plain).toList();
            case JsonPrimitive one when one.isNumber() -> one.getAsDouble();
            case JsonPrimitive one when one.isString() -> one.getAsString().replace('\\', '/');
            default -> value.toString();
        };
    }

    @Test
    void everyLineIsAsBefore() throws Exception {
        var folder = dir.toString().replace("\\", "\\\\");
        var golden = Files.readAllLines(Path.of("..", "daemon", "src", "test", "resources", "import-android.ndjson")).stream().map(line -> line.replace("@MEDIA@", folder)).toList();
        var told = read(null);
        for (var i = 0; i < Math.min(golden.size(), told.size()); i++) assertEquals(plain(JsonParser.parseString(golden.get(i))), plain(told.get(i)), "line " + (i + 1));
        assertEquals(golden.size(), told.size());
    }

    @Test
    void sinceLeavesOutWhatIsOlder() throws Exception {
        for (var since : List.of("1765000500", "1970-01-01")) {
            var ids = read(since).stream().filter(each -> each.get("event").getAsString().equals("message")).map(each -> each.getAsJsonObject("data").get("id").getAsString()).toList();
            assertTrue(ids.contains("A12"));
            assertEquals(since.startsWith("1970"), ids.contains("A1"));
        }
        assertThrows(IOException.class, () -> read("yesterday"));
    }

    @Test
    void whatCannotBeReadIsRefusedInWords() throws Exception {
        Files.createDirectories(dir.resolve("db/encrypted-original"));
        Files.writeString(dir.resolve("db/encrypted-original/msgstore.db.crypt15"), "x");
        var error = assertThrows(IOException.class, () -> AndroidBackup.read(dir.toString(), null, null, _ -> { }));
        assertTrue(error.getMessage().contains("decrypt"), error.getMessage());
        var other = Files.writeString(dir.resolve("msgstore.db"), "not a database");
        assertTrue(assertThrows(IOException.class, () -> AndroidBackup.read(other.toString(), null, null, _ -> { })).getMessage().contains("not a plain SQLite"));
    }
}
