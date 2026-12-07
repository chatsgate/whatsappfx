package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** "Check for updates" says what it can do without failing: no exe, a development build, a release, and jr's one JSON line read back. No network. */
class SelfUpdateTest {

    @AfterEach
    void clear() {
        for (var k : new String[]{AppVersion.EXE, AppVersion.JAR_URL, AppVersion.JAR_PATH, AppVersion.VERSION, AppVersion.CHANNEL}) System.clearProperty(k);
    }

    @Test
    void notFromTheExeSaysSo() {
        var b = AppVersion.now();
        assertFalse(b.fromExe());
        assertFalse(b.release());
        assertTrue(SelfUpdate.update(b).startsWith("You have a development build, not started from the whatsappfx program"));
    }

    @Test
    void aDevelopmentBuildSaysSoInsteadOfUpdating() {
        System.setProperty(AppVersion.EXE, "C:/tools/whatsappfx.exe");
        System.setProperty(AppVersion.JAR_PATH, "C:/build/ui/target/whatsappfx.jar");
        System.setProperty(AppVersion.VERSION, "1.0");
        var b = AppVersion.now();
        assertTrue(b.fromExe());
        assertFalse(b.release());
        var said = SelfUpdate.update(b);
        assertTrue(said.startsWith("You have a development build (it runs C:/build/ui/target/whatsappfx.jar): it does not update itself"), said);
    }

    @Test
    void aReleaseIsReadFromWhatJrHandsTheApp() {
        System.setProperty(AppVersion.EXE, "C:/no-such-folder/whatsappfx.exe");
        System.setProperty(AppVersion.JAR_URL, "https://example.org/whatsappfx-12345678.jar");
        System.setProperty(AppVersion.VERSION, "0.3.0-beta.1");
        System.setProperty(AppVersion.CHANNEL, "beta");
        var b = AppVersion.now();
        assertTrue(b.release());
        assertEquals("0.3.0-beta.1", b.version());
        assertEquals("beta", b.channel());
        assertTrue(b.cli().endsWith("whatsappcli.exe"), b.cli());
        assertFalse(b.cliPresent());
        assertNull(b.exeOnDisk());
        assertEquals("You have 0.3.0-beta.1 (beta channel). Checking for updates…", UpdateText.checking(b));
    }

    @Test
    void noChannelMeansStable() {
        System.setProperty(AppVersion.EXE, "C:/no-such-folder/whatsappfx.exe");
        System.setProperty(AppVersion.JAR_URL, "https://example.org/whatsappfx-12345678.jar");
        System.setProperty(AppVersion.VERSION, "0.3.0");
        assertEquals("You have 0.3.0 (stable channel). Checking for updates…", UpdateText.checking(AppVersion.now()));
    }

    @Test
    void jrsLineIsReadBack() {
        var out = "downloading...\n{\"status\":\"updated\",\"version\":\"0.3.0-beta.1\",\"latest\":\"0.3.0\",\"message\":\"Updated: 0.3.0-beta.1 -> 0.3.0. The new version runs from the next launch.\"}\n";
        var a = SelfUpdate.answer(out, 0);
        assertEquals("updated", a.status());
        assertEquals("0.3.0-beta.1", a.version());
        assertEquals("0.3.0", a.latest());
        var c = SelfUpdate.answer("{\"status\":\"current\",\"version\":\"0.3.0\",\"latest\":null,\"message\":\"Up to date: 0.3.0 (stable).\"}", 0);
        assertEquals("current", c.status());
        assertNull(c.latest());
        assertEquals("Up to date: 0.3.0 (stable).", c.message());
        var none = SelfUpdate.answer("", 1);
        assertEquals("error", none.status());
        assertTrue(none.message().contains("exit 1"), none.message());
    }
}
