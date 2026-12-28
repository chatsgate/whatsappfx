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
        }
        System.out.println("ALL PASSED");
        System.exit(0);
    }

    private static javafx.scene.image.Image snap(Stage stage) throws Exception {
        Thread.sleep(300);
        return ThemePreview.fx(() -> { var r = stage.getScene().getRoot(); r.applyCss(); r.layout(); return stage.getScene().snapshot(null); });
    }
}
