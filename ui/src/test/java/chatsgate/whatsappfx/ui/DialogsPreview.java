package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.DialogShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;
import static chatsgate.whatsappfx.ui.ThemePreview.fx;

/**
 * PRP 002W: every dialog of the app as it really opens (the app's own class, {@link Ask}), light and dark, with the keys shown and
 * hidden, over made-up data, saved as pictures; with checks that a dialog answers "left as it was" when it is closed, that none
 * stays open, and that hiding the keys leaves no key cap in any of them. Headless, like {@link ListPreview}: DialogsPreview [folder].
 */
public final class DialogsPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static volatile String tag = "";
    static final AtomicInteger SEEN = new AtomicInteger();

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/dialogs-preview"));
        var h = PreviewData.open().all().get(0);
        var ben = person("15550100032");
        one(h, "15550100032", "Ben", 0, System.currentTimeMillis() / 1000 - 4000, "Hello", false);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        Ask.shown = stage -> {
            try {
                var r = stage.getScene().getRoot();
                r.applyCss();
                r.layout();
                var caps = r.lookupAll(".key-cap").stream().filter(n -> n.isVisible()).count();
                if (!Keys.shown() && caps > 0) FAILED.add(tag + ": " + caps + " key caps although the keys are hidden");
                if (Keys.shown() && caps == 0) FAILED.add(tag + ": no key cap although the keys are shown");
                ThemePreview.save(stage.getScene().snapshot(null), tag + " " + SEEN.incrementAndGet() + " " + stage.getTitle().replaceAll("[^A-Za-z0-9 ]", ""));
            } catch (Exception e) {
                FAILED.add(tag + ": " + e);
            }
            Platform.runLater(stage::close);
        };
        for (var dark : new boolean[]{false, true}) for (var keys : new boolean[]{false, true}) {
            tag = (dark ? "dark" : "light") + (keys ? " keys" : "");
            SEEN.set(0);
            fx(() -> { App.fonts(); Theme.preview(dark, 8); Keys.preview(keys); return null; });
            ChatShots.open(h, ben, 1180, 860);
            check("delete", fx(() -> DialogShots.delete(h, "See you at the station at five, platform two")), false);
            check("quit", fx(() -> QuitAsk.ask(List.of("a call with Ben (personal)"))), false);
            fx(() -> { UnlinkConfirm.ask(h, DialogShots.window(h), () -> FAILED.add("unlinked although the dialog was closed")); return null; });
            fx(() -> { RecoveryCodeDialog.show(); return null; });
            fx(() -> { SettingsWindow.show(h); return null; });
            var w = fx(() -> SettingsWindow.window(h));
            fx(() -> { NumberSection.rename(w); NumberSection.shortName(w); NumberSection.add(w); return null; });
            fx(() -> { CallsSection.language(w); CallsSection.names(w); return null; });
            fx(() -> { AiSection.provider(w); AiSection.model(w); AiSection.address(w); AiSection.key(w); AiSection.instruction(w); return null; });
            fx(() -> { w.stage.hide(); return null; });
            var tip = fx(() -> { var t = Tips.of(Keys.tip("Search in this chat", "Shift+F2")); t.show(DialogShots.window(h).getScene().getRoot().lookup(".search-box"), 200, 200); return t; });
            Thread.sleep(300);
            ThemePreview.save(fx(() -> { var r = tip.getScene().getRoot(); r.applyCss(); r.layout(); return tip.getScene().snapshot(null); }), tag + " tooltip");
            fx(() -> { tip.hide(); return null; });
            Thread.sleep(300);
            var open = fx(() -> javafx.stage.Window.getWindows().stream().filter(x -> x instanceof javafx.stage.Stage s && s.getScene() != null
                    && s.getScene().getRoot().lookup(".ask-body") != null).count());
            if (open > 0) FAILED.add(tag + ": " + open + " dialogs still open");
            if (SEEN.get() != 14) FAILED.add(tag + ": " + SEEN.get() + " dialogs seen, 14 expected");
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED" : "FAILED: " + FAILED);
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void check(String what, boolean answered, boolean expected) {
        if (answered != expected) FAILED.add(tag + ": " + what + " answered " + answered);
        else System.out.println("  ok  " + tag + ": " + what + " left as it was");
    }
}
