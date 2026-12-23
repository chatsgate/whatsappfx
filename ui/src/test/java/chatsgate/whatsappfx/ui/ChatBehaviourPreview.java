package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.chat.DraftShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;

/** Unsent text per chat, the list's end while writing, older messages by scrolling: the real window on made-up chats. Headless, like {@link ListPreview}. */
public final class ChatBehaviourPreview {

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        var h = PreviewData.open().all().get(0);
        String a = person("15550100031"), b = person("15550100032");
        var t = System.currentTimeMillis() / 1000 - 400_000;
        chat(h, a, "Long chat", 0, t + 250 * 600);
        for (var i = 0; i < 250; i++) h.ingest.message(msg(h, a, "n" + i, i % 3 == 0, t + i * 600, "Message number " + i + (i % 5 == 0 ? "\nwith a second line\nand a third" : ""), "Anna"));
        one(h, "15550100032", "Ben", 0, t, "Hello", false);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); Theme.preview(false, 8); return null; });
        var failed = DraftShots.run(h, a, b);
        System.out.println(failed.isEmpty() ? "ALL PASSED" : "FAILED: " + failed);
        System.exit(failed.isEmpty() ? 0 : 1);
    }
}
