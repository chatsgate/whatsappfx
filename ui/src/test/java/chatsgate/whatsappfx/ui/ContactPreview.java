package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.ContactShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;

/** Pictures and checks of the contact card. Headless, like {@link ListPreview}: ContactPreview [folder]. */
public final class ContactPreview {

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/contact-preview"));
        var h = PreviewData.open().all().get(0);
        var ben = person("15550100032");
        one(h, "15550100032", "Ben", 0, System.currentTimeMillis() / 1000 - 4000, "Hello", false);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        var failed = new ArrayList<String>();
        for (var dark : new boolean[]{false, true}) {
            var t = dark ? "dark" : "light";
            ThemePreview.fx(() -> { App.fonts(); Theme.preview(dark, 8); return null; });
            ChatShots.open(h, ben, 1180, 860);
            ThemePreview.save(ChatShots.snap(h), t + " chat");
            ContactShots.open(h, ben);
            ContactShots.note("Met at the spring fair.\nPrefers calls after 6.");
            ThemePreview.save(ContactShots.snap(), t + " card");
            ContactShots.naming("Ben Example");
            ThemePreview.save(ContactShots.snap(), t + " naming");
            var said = ContactShots.refused();
            System.out.println(said);
            if (!said.contains("Not saved") || !said.endsWith("still typed: Ben Example")) failed.add("refused: " + said);
            var note = ContactShots.noteAfterReopening(h, ben);
            if (!note.equals("Met at the spring fair.\nPrefers calls after 6.")) failed.add("note after reopening: " + note);
            ContactShots.close();
            ThemePreview.save(ContactShots.group(h), t + " group");
        }
        System.out.println(failed.isEmpty() ? "ALL PASSED" : "FAILED: " + failed);
        System.exit(failed.isEmpty() ? 0 : 1);
    }
}
