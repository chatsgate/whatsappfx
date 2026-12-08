package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** What install may take away or trust: only the earlier preview's own script and jars, and the checksum of the exact asset. */
class SelfInstallTest {

    @TempDir Path home;

    @Test
    void onlyThePreviewsScriptIsTakenForIt() throws IOException {
        var f = home.resolve("whatsappfx");
        assertFalse(SelfInstall.oldScript(f, "whatsappfx"));
        Files.writeString(f, "#!/bin/sh\necho mine\n");
        assertFalse(SelfInstall.oldScript(f, "whatsappfx"));
        Files.writeString(f, "#!/bin/sh\nexec java -jar \"$HOME/.local/share/whatsappfx/whatsappfx.jar\" \"$@\"\n");
        assertTrue(SelfInstall.oldScript(f, "whatsappfx"));
    }

    @Test
    void theFolderStaysWhileSomethingElseIsInIt() throws IOException {
        var dir = Files.createDirectories(home.resolve(".local/share/whatsappfx"));
        Files.writeString(dir.resolve("whatsappfx.jar"), "x");
        Files.writeString(dir.resolve("whatsappcli.jar"), "x");
        SelfInstall.removeOldJar(home, "whatsappfx.jar");
        assertTrue(Files.exists(dir.resolve("whatsappcli.jar")));
        SelfInstall.removeOldJar(home, "whatsappcli.jar");
        assertFalse(Files.exists(dir));
    }

    @Test
    void theSumOfTheExactAsset() {
        var sums = "aaa  whatsappcli.exe\nbbb  whatsappcli-macos-arm64\n";
        assertEquals("bbb", SelfInstall.sumOf(sums, "whatsappcli-macos-arm64"));
        assertNull(SelfInstall.sumOf(sums, "whatsappcli"));
    }
}
