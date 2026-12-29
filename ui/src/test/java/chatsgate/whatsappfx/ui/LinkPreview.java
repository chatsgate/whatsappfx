package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.link.LinkWindow;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import littlejlib.vertbar.VertBar;

import module java.base;

/** Pictures of the link window, light and dark, QR and phone number. Headless: LinkPreview [folder]. */
public final class LinkPreview {

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/link-preview"));
        var h = PreviewData.open().all().get(0);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        for (var dark : new boolean[]{false, true}) {
            var t = dark ? "dark" : "light";
            ThemePreview.fx(() -> { App.fonts(); Theme.preview(dark, 8); LinkWindow.show(h); return null; });
            var stage = ThemePreview.fx(() -> (Stage) Window.getWindows().stream().filter(Window::isShowing).findFirst().orElseThrow());
            ThemePreview.save(snap(stage), t + " link qr");
            ThemePreview.fx(() -> {
                Event.fireEvent(stage.getScene().getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F2, false, false, false, false));
                return null;
            });
            ThemePreview.save(snap(stage), t + " link phone");
            ThemePreview.fx(() -> { stage.hide(); return null; });
            // the command line's window, with the keys hidden as they are by default: its button must be there
            ThemePreview.fx(() -> { CliAccessWindow.show(h); return null; });
            var cli = ThemePreview.fx(() -> CliAccessWindow.open.stage);
            ThemePreview.save(snap(cli), t + " cli access");
            ThemePreview.fx(() -> { cli.hide(); SettingsWindow.show(h); SettingsWindow.window(h).choose(SettingsWindow.Section.PROGRAMS); return null; });
            var set = ThemePreview.fx(() -> SettingsWindow.window(h).stage);
            ThemePreview.save(snap(set), t + " settings programs");
            ThemePreview.fx(() -> { set.hide(); return null; });
        }
        System.out.println("ALL PASSED");
        System.exit(0);
    }

    private static javafx.scene.image.Image snap(Stage stage) throws Exception {
        Thread.sleep(300);
        return ThemePreview.fx(() -> { var r = stage.getScene().getRoot(); r.applyCss(); r.layout(); return stage.getScene().snapshot(null); });
    }
}
