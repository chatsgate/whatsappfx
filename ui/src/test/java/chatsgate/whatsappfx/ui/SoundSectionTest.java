package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.scene.control.Label;
import javafx.scene.input.*;
import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Settings, Sound: what it says of a device that is there and of one that is gone, and the quiet test's switch. Pictures in target/sound. */
class SoundSectionTest {

    @Test
    void rowsAndQuietTest() throws Exception {
        assumeTrue(headless(), "a window is opened: only with -Pheadless");
        start();
        ThemePreview.out = Files.createDirectories(Path.of("target/sound"));
        var hub = PreviewData.open().all().get(0);
        var c = hub.config;
        SoundSection.readAt = Long.MAX_VALUE; // the PC's own devices are not asked
        SoundSection.microphones = List.of("Microphone (Example USB)", "Headset (Example)");
        SoundSection.speakers = List.of("Speakers (Example)", "Headset (Example)");
        c.callMicrophone("Microphone (Example USB)");
        c.ringDevice("Desk speaker (Example)");
        c.quietTest(0);
        fx(() -> { SettingsWindow.show(hub); SettingsWindow.window(hub).choose(SettingsWindow.Section.SOUND); return null; });
        var text = text(hub);
        assertTrue(text.contains("Microphone (Example USB), for calls and voice messages"), text);
        assertTrue(text.contains("System default, for calls"), text);
        assertTrue(text.contains("Desk speaker (Example), not connected now: the system default is used"), text);
        shot(hub, "sound-light");
        press(hub, KeyCode.F6);
        assertTrue(c.quietTest() && Config.load().quietTest(), "on, and kept across a restart");
        assertTrue(c.quietTestUntil() - System.currentTimeMillis() <= 4 * 3_600_000L);
        assertTrue(text(hub).contains("Quiet test: on until"));
        fx(() -> { Theme.preview(true, 8); SettingsWindow.window(hub).refresh(); return null; });
        shot(hub, "sound-quiet-dark");
        press(hub, KeyCode.F6);
        assertFalse(c.quietTest() || Config.load().quietTest());
        fx(() -> { Theme.preview(false, 8); SettingsWindow.window(hub).stage.hide(); return null; });
        c.callMicrophone("");
        c.ringDevice("");
        SoundSection.readAt = 0;
    }

    static String text(chatsgate.whatsappfx.daemon.Hub h) throws Exception {
        return fx(() -> SettingsWindow.window(h).content.getChildren().stream().flatMap(n -> n.lookupAll(".label").stream()).map(n -> ((Label) n).getText()).collect(java.util.stream.Collectors.joining("\n")));
    }

    static void press(chatsgate.whatsappfx.daemon.Hub h, KeyCode k) throws Exception {
        fx(() -> { javafx.event.Event.fireEvent(SettingsWindow.window(h).stage.getScene().getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", k, false, false, false, false)); return null; });
    }

    static void shot(chatsgate.whatsappfx.daemon.Hub h, String name) throws Exception {
        ThemePreview.save(fx(() -> { var s = SettingsWindow.window(h).stage.getScene(); s.getRoot().applyCss(); s.getRoot().layout(); return s.snapshot(null); }), name);
    }
}
