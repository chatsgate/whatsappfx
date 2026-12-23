package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.ChatWindow;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import littlejlib.vertbar.VertBar;

import module java.base;

/** PRP 002D: pictures of the chats window with nothing at the bottom (the default), the memory figure, and both. Headless, like {@link ListPreview}. */
public final class BottomBarPreview {

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/bottombar-preview"));
        var h = PreviewData.open().all().get(0);
        PreviewChats.add(h);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); Theme.preview(false, 8); return null; });
        ChatShots.open(h, null, 1100, 700);
        for (var s : new String[]{"0-0", "0-1", "1-1"}) {
            ThemePreview.fx(() -> {
                h.config.showKeys(s.startsWith("1"));
                h.config.showMemory(s.endsWith("1"));
                ChatWindow.bottomChanged();
                return null;
            });
            Thread.sleep(1500);
            ChatShots.settle(h);
            ThemePreview.save(ChatShots.snap(h), "bottom-" + s);
        }
        ChatShots.close(h);
        System.out.println("pictures in " + ThemePreview.out.toAbsolutePath());
        System.exit(0);
    }
}
