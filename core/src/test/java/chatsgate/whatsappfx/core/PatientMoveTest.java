package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.wire.PatientMove;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A state file replaced while another program still reads it: refused at first, done as soon as it is let go. */
class PatientMoveTest {

    @TempDir Path dir;

    @Test
    void waitsForAFileThatIsHeldForAMoment() throws Exception {
        var target = Files.writeString(dir.resolve("state.json"), "old");
        var tmp = Files.writeString(dir.resolve("state.json.tmp"), "new");
        var held = new RandomAccessFile(target.toFile(), "r"); // opened without leave to delete it, as some programs do
        var refused = false;
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            refused = true;
        }
        assumeTrue(refused, "this system lets a file in use be replaced");
        Thread.ofVirtual().start(() -> {
            try (held) {
                Thread.sleep(300);
            } catch (Exception ignored) {
            }
        });
        PatientMove.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        assertEquals("new", Files.readString(target));
    }

    @Test
    void aMissingFileIsToldAtOnce() {
        var t = System.nanoTime();
        assertThrows(NoSuchFileException.class, () -> PatientMove.move(dir.resolve("none"), dir.resolve("other")));
        assertTrue(System.nanoTime() - t < 1_000_000_000L);
    }
}
