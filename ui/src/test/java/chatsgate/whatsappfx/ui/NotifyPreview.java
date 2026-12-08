package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.theme.Theme;
import chatsgate.whatsappfx.wire.Paths2;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import littlejlib.vertbar.VertBar;

import module java.base;

/**
 * PRP 001J: notification switches, the call choice, the old marker files and the no-key texts, over made-up data. Run with a scratch
 * {@code WHATSAPPFX_HOME} and a scratch {@code -Duser.home} (the speech keys are read from there), no speech key variables set.
 */
public final class NotifyPreview {

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/notify-preview"));
        var accounts = PreviewData.open();
        var h = accounts.all().get(0);
        var c = accounts.config;
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); Theme.preview(false, 8); return null; });
        try {
            markers(c);
            switches(c, h);
            window(c, h);
            keys(c);
        } catch (Exception e) {
            e.printStackTrace();
            AboutPreview.FAILED.add("stopped by " + e);
        }
        System.out.println(AboutPreview.FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + AboutPreview.FAILED);
        System.exit(AboutPreview.FAILED.isEmpty() ? 0 : 1);
    }

    static void markers(Config c) throws Exception {
        Files.writeString(Paths2.home().resolve("sound.off"), "off");
        Files.writeString(Paths2.home().resolve("ring.off"), "off");
        Sound.use(c);
        check("old sound.off and ring.off become settings", !Sound.on() && c.callNotice().equals("card")
                && !Files.exists(Paths2.home().resolve("sound.off")) && !Files.exists(Paths2.home().resolve("ring.off")));
        c.notifyGlobal("sounds", true);
        c.callNotice("ring");
    }

    static void switches(Config c, Hub h) {
        check("all on by default", c.notifyOn(h.account, "cards") && c.notifyOn(h.account, "balloons") && c.notifyOn(h.account, "sounds"));
        c.notifyOffFor(h.account, "cards", true);
        check("off for one number only", !c.notifyOn(h.account, "cards") && c.notifyOn("work", "cards") && c.notifyOn(h.account, "sounds"));
        check("per number choice is persisted", Config.load().notifyOffFor(h.account, "cards"));
        c.notifyOffFor(h.account, "cards", false);
        c.notifications(false);
        check("switch over all", !c.notifyOn("work", "cards") && !Sound.on() && !Config.load().notifications());
        c.notifications(true);
        check("parts come back as they were", c.notifyOn("work", "cards") && Sound.on());
    }

    static void window(Config c, Hub h) throws Exception {
        ThemePreview.fx(() -> { SettingsWindow.show(h); var w = SettingsWindow.window(h); w.stage.setWidth(980); w.stage.setHeight(660); w.choose(SettingsWindow.Section.NOTIFICATIONS); return null; });
        press(h, KeyCode.F2);
        check("F2 turns notifications off", !c.notifications());
        press(h, KeyCode.F2);
        press(h, KeyCode.F4);
        check("F4 turns balloons off", c.notifications() && !c.notifyGlobal("balloons"));
        press(h, KeyCode.F6);
        check("F6 turns cards off for this number", c.notifyOffFor(h.account, "cards"));
        press(h, KeyCode.F9);
        check("F9 steps to card only", c.callNotice().equals("card"));
        press(h, KeyCode.F9);
        check("then nothing", c.callNotice().equals("none") && Config.load().callNotice().equals("none"));
        shot(h, "notifications-light");
        ThemePreview.fx(() -> { Theme.preview(true, 8); SettingsWindow.window(h).refresh(); return null; });
        shot(h, "notifications-dark");
        ThemePreview.fx(() -> { SettingsWindow.window(h).choose(SettingsWindow.Section.CALLS); return null; });
        var texts = ThemePreview.fx(() -> SettingsWindow.window(h).content.getChildren().stream().flatMap(n -> n.lookupAll(".row-title").stream()).map(n -> ((Label) n).getText()).toList());
        shot(h, "calls-no-keys");
        check("calls section says both keys are missing", ThemePreview.fx(() -> KeyHelp.missing(c)).startsWith("No Deepgram key"));
        System.out.println("      " + texts);
    }

    static void keys(Config c) throws Exception {
        check("no dictation key in an empty home", KeyHelp.noDictationKey());
        var dir = Files.createDirectories(Path.of(System.getProperty("user.home"), "speechfx", "keys"));
        Files.writeString(dir.resolve("deepgram_keys.xml"), "<keys><deepgram_key account=\"x\" enabled=\"n\">made-up</deepgram_key></keys>");
        System.out.println("      with only a switched off key, no dictation key: " + KeyHelp.noDictationKey());
        Files.writeString(dir.resolve("deepgram_keys.xml"), "<keys><deepgram_key account=\"x\" enabled=\"y\">made-up</deepgram_key></keys>");
        check("a key is found", !KeyHelp.noDictationKey());
        check("only Groq missing", "No Groq key: second pass off".equals(KeyHelp.missing(c)));
    }

    static void press(Hub h, KeyCode k) throws Exception {
        ThemePreview.fx(() -> { var s = SettingsWindow.window(h).stage.getScene(); javafx.event.Event.fireEvent(s.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", k, false, false, false, false)); return null; });
    }

    static void shot(Hub h, String name) throws Exception {
        Thread.sleep(300);
        ThemePreview.save(ThemePreview.fx(() -> { var s = SettingsWindow.window(h).stage.getScene(); s.getRoot().applyCss(); s.getRoot().layout(); return s.snapshot(null); }), name);
    }

    static void check(String what, boolean ok) { AboutPreview.check(what, ok); }
}
