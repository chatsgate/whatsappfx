package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.ai.*;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.AiShots;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.ThemePreview.*;

/**
 * PRP 002K: the AI pane and its settings section as pictures, light and dark, in three window widths, over made-up chats. The drafts
 * are put in by hand and the key is invented: no provider is called. Headless, run like {@link ThemePreview}. Windows only (see AiKeysTest).
 */
public final class AiPreview {

    static final String DRAFT = "Good morning! Yes, I am at the clock tower at 9:15 with the maps. Who brings the tea?";

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/ai-preview"));
        var h = PreviewData.open().all().get(0);
        PreviewChats.add(h);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) shots(h, dark);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void shots(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        fx(() -> { Theme.preview(dark, 8); return null; });
        AiKeys.remove(AiProvider.GROQ);
        h.config.aiAgreed("groq", false);
        settings(h, "1-settings-off-" + t);
        ChatShots.open(h, PreviewChats.TRIP, 1180, 760);
        save(ChatShots.snap(h), "2-closed-" + t);
        AiShots.open(h, false, "", "");
        save(ChatShots.snap(h), "3-no-key-" + t);
        AiKeys.put(AiProvider.GROQ, "invented");
        AiShots.open(h, false, "", "");
        AiShots.go(h);
        save(ChatShots.snap(h), "4-asked-first-" + t);
        AiShots.open(h, false, "", DRAFT);
        save(ChatShots.snap(h), "5-answer-1180-" + t);
        for (var width : new int[]{1600, 780}) {
            ChatShots.size(h, width, 760);
            AiShots.open(h, true, "Shorter, and ask about the tea", DRAFT);
            check(t + " " + width + ": every control stands inside the pane", AiShots.outside(h).isEmpty());
            save(ChatShots.snap(h), "6-write-" + width + "-" + t);
        }
        ChatShots.size(h, 760, 480);
        save(ChatShots.snap(h), "7-least-" + t);
        AiShots.empty(h);
        ChatShots.close(h);
        settings(h, "8-settings-on-" + t);
    }

    static void settings(Hub h, String name) throws Exception {
        fx(() -> { SettingsWindow.showAi(h); var w = SettingsWindow.window(h); w.stage.setWidth(980); w.stage.setHeight(660); return null; });
        Thread.sleep(300);
        save(fx(() -> { var s = SettingsWindow.window(h).stage.getScene(); s.getRoot().applyCss(); s.getRoot().layout(); return s.snapshot(null); }), name);
        fx(() -> { SettingsWindow.window(h).stage.hide(); return null; });
    }
}
