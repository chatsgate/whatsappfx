package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** The sentences of "Check for updates" and About, for every case that can happen, from plain values: no exe, no network. */
class UpdateTextTest {

    static final String EXE = "C:\\apps\\whatsappfx\\whatsappfx.exe", CLI = "C:\\apps\\whatsappfx\\whatsappcli.exe";

    static AppBuild release(String version, String channel) {
        return new AppBuild().fromExe(true).release(true).version(version).channel(channel).exe(EXE).exeOnDisk(version).cli(CLI).cliPresent(true).cliVersion(version);
    }

    static AppBuild dev() {
        return new AppBuild().fromExe(true).release(false).version("1.0").channel("stable").jarPath("C:/src/ui/target/whatsappfx.jar")
                .exe(EXE).exeOnDisk("1.0").cli(CLI).cliPresent(true).cliVersion("1.0");
    }

    static JrAnswer jr(String status, String version, String latest, String message) {
        return new JrAnswer().status(status).version(version).latest(latest).message(message);
    }

    @Test
    void theVersionIsSaidBeforeChecking() {
        assertEquals("You have 0.3.0-beta.1 (beta channel). Checking for updates…", UpdateText.checking(release("0.3.0-beta.1", "beta")));
        assertEquals("You have 0.3.0 (stable channel). Checking for updates…", UpdateText.checking(release("0.3.0", "stable")));
    }

    @Test
    void theTrayItemNamesTheVersion() {
        assertEquals("Check for updates  ·  you have 0.3.0-beta.1, beta channel", UpdateText.menu(release("0.3.0-beta.1", "beta")));
        assertEquals("Check for updates  ·  development build", UpdateText.menu(dev()));
    }

    @Test
    void upToDate() {
        var line = UpdateText.result(jr("current", "0.3.0", null, "Up to date: 0.3.0 (stable)."), jr("current", "0.3.0", null, "Up to date: 0.3.0 (stable)."));
        assertEquals("Up to date: 0.3.0 (stable).", line);
    }

    @Test
    void updatedFromTheBetaToTheStableRelease() {
        var line = UpdateText.result(jr("updated", "0.3.0-beta.1", "0.3.0", "Updated: 0.3.0-beta.1 -> 0.3.0. The new version runs from the next launch."),
                jr("updated", "0.3.0-beta.1", "0.3.0", "Updated: 0.3.0-beta.1 -> 0.3.0. The new version runs from the next launch."));
        assertEquals("Updated to 0.3.0: restart WhatsappFx to use it. whatsappcli: updated to 0.3.0.", line);
    }

    @Test
    void aFailureSaysWhyOnOneLine() {
        var line = UpdateText.result(jr("error", "0.3.0", null, "Could not fetch the update file:\nhttps://example.org/update/whatsappfx.json"),
                jr("current", "0.3.0", null, "Up to date: 0.3.0 (stable)."));
        assertEquals("Update check failed: Could not fetch the update file: https://example.org/update/whatsappfx.json", line);
    }

    @Test
    void whatsappcliIsNamedWhenItIsMissingOrEndsElsewhere() {
        var current = jr("current", "0.3.0", null, "Up to date: 0.3.0 (stable).");
        assertEquals("Up to date: 0.3.0 (stable). whatsappcli is not beside it, so it was not updated.", UpdateText.result(current, null));
        assertEquals("Up to date: 0.3.0 (stable). whatsappcli: updated to 0.3.0.", UpdateText.result(current, jr("updated", "0.2.0-beta.1", "0.3.0", "Updated.")));
        assertEquals("Up to date: 0.3.0 (stable). whatsappcli: Could not download a verified update. Nothing was changed.",
                UpdateText.result(current, jr("error", "0.2.0-beta.1", null, "Could not download a verified update. Nothing was changed.")));
        assertEquals("Updated to 0.3.0: restart WhatsappFx to use it. whatsappcli: Up to date: 0.3.1 (stable).",
                UpdateText.result(jr("updated", "0.2.0", "0.3.0", "Updated."), jr("current", "0.3.1", null, "Up to date: 0.3.1 (stable).")));
    }

    @Test
    void aDevelopmentBuildSaysSo() {
        assertEquals("You have a development build (it runs C:/src/ui/target/whatsappfx.jar): it does not update itself. Build it again from the source, or install a release.",
                UpdateText.notUpdatable(dev()));
        assertTrue(UpdateText.notUpdatable(new AppBuild().version("dev").channel("stable")).startsWith("You have a development build, not started from the whatsappfx program"));
        assertEquals("WhatsappFx, development build", UpdateText.aboutTitle(dev()));
        assertTrue(UpdateText.aboutSub(dev()).startsWith("It runs C:/src/ui/target/whatsappfx.jar and does not update itself."));
        assertEquals("Command line: whatsappcli, development build", UpdateText.cliTitle(dev()));
        assertEquals("The same build as the app.", UpdateText.cliSub(dev()));
        assertFalse(UpdateText.cliWarn(dev()));
    }

    @Test
    void aboutNamesTheAppAndTheCommandLine() {
        var b = release("0.3.0-beta.1", "beta");
        assertEquals("WhatsappFx 0.3.0-beta.1", UpdateText.aboutTitle(b));
        assertEquals("Beta channel. " + UpdateText.ABOUT, UpdateText.aboutSub(b));
        assertEquals("Command line: whatsappcli 0.3.0-beta.1", UpdateText.cliTitle(b));
        assertEquals("The same build as the app.", UpdateText.cliSub(b));
        assertFalse(UpdateText.cliWarn(b));
    }

    @Test
    void aboutSaysWhenTheyDiffer() {
        var b = release("0.3.0", "stable").cliVersion("0.2.0-beta.1");
        assertEquals("Command line: whatsappcli 0.2.0-beta.1", UpdateText.cliTitle(b));
        Keys.preview(true);
        assertEquals("NOT the same build as the app (0.3.0): F5 updates both to the newest release.", UpdateText.cliSub(b));
        Keys.preview(false);
        assertEquals("NOT the same build as the app (0.3.0): Check for updates brings both to the newest release.", UpdateText.cliSub(b));
        assertTrue(UpdateText.cliWarn(b));
        var missing = release("0.3.0", "stable").cliPresent(false).cliVersion(null);
        assertEquals("Not found beside whatsappfx.exe, in " + Path.of(EXE).getParent() + ". Install both from the same release.", UpdateText.cliSub(missing));
        assertTrue(UpdateText.cliWarn(missing));
    }

    @Test
    void aboutSaysWhenANewerExeWaitsForARestart() {
        var b = release("0.3.0-beta.1", "beta").exeOnDisk("0.3.0").cliVersion("0.3.0");
        assertEquals("Beta channel. 0.3.0 is installed: restart WhatsappFx to use it. " + UpdateText.ABOUT, UpdateText.aboutSub(b));
        assertTrue(UpdateText.cliSub(b).startsWith("The same build as the whatsappfx.exe installed beside it"), UpdateText.cliSub(b));
        assertFalse(UpdateText.cliWarn(b));
    }
}
