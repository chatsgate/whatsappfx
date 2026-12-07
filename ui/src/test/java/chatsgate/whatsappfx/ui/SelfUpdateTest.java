package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** "Check for updates" says what it can do without failing: no exe, a development build, and jr's one JSON line read back. */
class SelfUpdateTest {

    @AfterEach
    void clear() {
        for (var k : new String[]{SelfUpdate.EXE, SelfUpdate.JAR_URL, SelfUpdate.JAR_PATH}) System.clearProperty(k);
    }

    @Test
    void notFromTheExeSaysSo() {
        assertTrue(SelfUpdate.update().startsWith("Not started from the whatsappfx program"));
    }

    @Test
    void aDevelopmentBuildSaysSoInsteadOfUpdating() {
        System.setProperty(SelfUpdate.EXE, "C:/tools/whatsappfx.exe");
        System.setProperty(SelfUpdate.JAR_PATH, "C:/build/ui/target/whatsappfx.jar");
        var said = SelfUpdate.update();
        assertTrue(said.startsWith("This is a development build"), said);
        assertTrue(said.contains("C:/build/ui/target/whatsappfx.jar"), said);
    }

    @Test
    void jrsLineIsReadBack() {
        var out = "downloading...\n{\"status\":\"updated\",\"version\":\"0.2.0\",\"latest\":\"0.3.0\",\"message\":\"Updated: 0.2.0 -> 0.3.0. The new version runs from the next launch.\"}\n";
        assertEquals("Updated: 0.2.0 -> 0.3.0. The new version runs from the next launch.", SelfUpdate.answer(out, 0));
        assertEquals("current", SelfUpdate.answer("{\"status\":\"current\"}", 0));
        assertTrue(SelfUpdate.answer("", 1).contains("exit 1"));
    }
}
