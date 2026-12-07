package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

/**
 * PRP 001B: Settings, About says which build runs and whether the whatsappcli beside it is the same build, with the versions read
 * from real exes (their ProductVersion) and the rest as jr hands it to the app. One picture per case, light theme. Headless, run
 * like {@link ThemePreview}. Arguments: the folder for the pictures, then any number of folders that each hold a whatsappfx.exe and
 * a whatsappcli.exe (copies of release exes; nothing is run). A development build is rendered last.
 */
public final class AboutPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/about-preview"));
        var h = PreviewData.open().all().get(0);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); Theme.preview(false, 8); return null; });
        try {
            for (var i = 1; i < args.length; i++) release(h, Path.of(args[i]), "0" + i);
            dev(h);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void release(Hub h, Path folder, String n) throws Exception {
        var exe = folder.resolve("whatsappfx.exe");
        var app = ExeVersion.of(exe);
        var cli = ExeVersion.of(folder.resolve("whatsappcli.exe"));
        check(n + ": the exes have versions (" + app + ", " + cli + ")", app != null && cli != null);
        var channel = app.contains("-") ? "beta" : "stable";
        System.setProperty(AppVersion.EXE, exe.toString());
        System.setProperty(AppVersion.JAR_URL, "https://example.org/releases/download/v" + app + "/whatsappfx-12345678.jar");
        System.setProperty(AppVersion.VERSION, app);
        System.setProperty(AppVersion.CHANNEL, channel);
        var t = texts(h, "about-" + n + "-" + app + "-cli-" + cli);
        check(n + ": title names the app's version", t.contains("WhatsappFx " + app));
        check(n + ": the channel is said", t.stream().anyMatch(s -> s.startsWith(Character.toUpperCase(channel.charAt(0)) + channel.substring(1) + " channel.")));
        check(n + ": the command line's version is shown", t.contains("Command line: whatsappcli " + cli));
        check(n + ": same build or not, said", t.contains(app.equals(cli) ? "The same build as the app." : "NOT the same build as the app (" + app + "): F5 updates both to the newest release."));
        check(n + ": the tray item names the version", UpdateText.menu(AppVersion.now()).equals("Check for updates  ·  you have " + app + ", " + channel + " channel"));
    }

    static void dev(Hub h) throws Exception {
        for (var k : new String[]{AppVersion.EXE, AppVersion.JAR_URL, AppVersion.VERSION, AppVersion.CHANNEL}) System.clearProperty(k);
        var t = texts(h, "about-dev");
        check("dev: says development build", t.contains("WhatsappFx, development build"));
        check("dev: F5 says it does not update itself", t.contains("A development build does not update itself: build it again from the source, or install a release."));
    }

    /** Opens Settings on About, saves its picture, returns every row's title and line. */
    static List<String> texts(Hub h, String picture) throws Exception {
        ThemePreview.fx(() -> { SettingsWindow.show(h); var w = SettingsWindow.window(h); w.stage.setWidth(980); w.stage.setHeight(660); w.choose(SettingsWindow.Section.ABOUT); return null; });
        Thread.sleep(300);
        var t = ThemePreview.fx(() -> SettingsWindow.window(h).content.lookupAll(".label").stream().map(n -> ((Label) n).getText()).toList());
        System.out.println("      " + String.join("  |  ", t));
        check(picture + ": F5 checks for updates", ThemePreview.fx(() -> SettingsWindow.window(h).acts.stream().anyMatch(a -> a.key() == KeyCode.F5)));
        ThemePreview.save(ThemePreview.fx(() -> { var s = SettingsWindow.window(h).stage.getScene(); s.getRoot().applyCss(); s.getRoot().layout(); return s.snapshot(null); }), picture);
        ThemePreview.fx(() -> { SettingsWindow.window(h).stage.hide(); return null; });
        return t;
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
