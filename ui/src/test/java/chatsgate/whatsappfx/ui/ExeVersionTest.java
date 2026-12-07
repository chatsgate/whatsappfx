package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** The version string of an exe, read without running it: the java.exe running this test has one; a missing file has none. */
class ExeVersionTest {

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aRealExeHasOne() {
        var java = Path.of(ProcessHandle.current().info().command().orElseThrow());
        var v = ExeVersion.of(java);
        assertNotNull(v, java.toString());
        assertTrue(Character.isDigit(v.charAt(0)), v);
        assertSame(v, ExeVersion.of(java), "read once, then kept while the file is unchanged");
    }

    @Test
    void aMissingFileHasNone() {
        assertNull(ExeVersion.of(Path.of("no-such-folder", "whatsappcli.exe")));
        assertNull(ExeVersion.of(null));
    }
}
