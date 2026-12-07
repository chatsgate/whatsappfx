package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.ListShots;
import chatsgate.whatsappfx.ui.notify.CardShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.scene.image.Image;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;

/**
 * PRP 0018: every chat list row shows its name and last message on exactly one line, cut with "…", never a second line peeking out;
 * the formatting markers are gone from the preview, line breaks and bullets read as one line; emoji do not raise the line; the chat
 * title the same; a notification card shows whole lines only. Narrow and wide windows, light and dark. Headless, like {@link ThemePreview}.
 */
public final class ListPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final String LONG_NAME = "Nora and the very long name of a family group that never fits";
    static final String MULTI = "*Today's plan* for the _whole_ family:\n- breakfast at 8\n- park at 10 🌳\n\nSee you all there, and bring the ~old~ new maps",
            EMOJI = "🎉🎉 Party at 8 🎂🎈 bring 🍕 and 🥤 everyone 🙌🙌🙌 it will be fun 😄😄 see you 👋",
            HINDI = "नमस्ते *दोस्त*, कल सुबह पार्क में मिलते हैं, फिर नाश्ता करेंगे और उसके बाद घर चलेंगे";

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/list-preview"));
        var accounts = PreviewData.open();
        var h = accounts.all().get(0);
        PreviewChats.add(h);
        add(h);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) for (var width : new int[]{780, 1600}) list(h, dark, width);
            card(h);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void add(Hub h) {
        var t = LocalDate.now().atTime(11, 0).atZone(ZoneId.systemDefault()).toEpochSecond();
        var family = "120363000000000009@g.us";
        chat(h, family, LONG_NAME, 2, t + 30);
        var m = msg(h, family, "l1", false, t + 30, MULTI, "Nora");
        m.addProperty("sender", person("15550100011"));
        h.ingest.message(m);
        one(h, "15550100012", "Party", 0, t + 20, EMOJI, false);
        one(h, "15550100013", "Morning walk", 0, t + 10, HINDI, true);
    }

    static void list(Hub h, boolean dark, int width) throws Exception {
        var t = (dark ? "dark" : "light") + " " + width + " px";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, "120363000000000009@g.us", width, 860);
        // the last lines are fetched as the rows are first drawn
        for (var i = 0; i < 40 && ListShots.rows(h).stream().anyMatch(r -> r.split(" \\| ")[1].isEmpty()); i++) ChatShots.settle(h);
        var rows = ListShots.rows(h);
        rows.forEach(r -> System.out.println("      " + r));
        for (var r : rows) {
            var p = r.split(" \\| ");
            var height = Double.parseDouble(p[2]);
            var needs = Double.parseDouble(p[3]);
            var wide = p[4].split("/");
            check(t + ": one line, never a second one: " + p[0], height <= 20.5 && needs <= height + 0.5 && Double.parseDouble(wide[0]) <= Double.parseDouble(wide[1]) + 1);
        }
        var family = rows.stream().filter(r -> r.startsWith("Nora")).findFirst().orElse("");
        check(t + ": the long name and last line are cut with … : " + family, family.split(" \\| ")[0].endsWith("…") && family.split(" \\| ")[1].endsWith("…"));
        check(t + ": no markers, the lines read as one: " + family, family.contains("Today's plan for the whole family: • breakfast at 8") || family.split(" \\| ")[1].length() < 60 && family.contains("Today's plan") && !family.contains("*"));
        var party = rows.stream().filter(r -> r.startsWith("Party")).findFirst().orElse("");
        check(t + ": emoji line cut whole, as tall as the others: " + party, party.split(" \\| ")[1].endsWith("…") || width > 1500);
        check(t + ": the chat title on one line: " + ListShots.title(h), ListShots.title(h).endsWith("…") || width > 1500);
        ThemePreview.save(ChatShots.snap(h), "01-list-" + (dark ? "dark" : "light") + "-" + width);
        ChatShots.close(h);
    }

    static void card(Hub h) throws Exception {
        var shot = ThemePreview.fx(() -> CardShots.message(h, MULTI + "\n" + EMOJI + "\n" + HINDI));
        var height = (double) shot[2];
        System.out.println("      card text: " + String.valueOf(shot[1]).replace("\n", "\\n") + "  (" + height + " px)");
        check("card: no markers in the text", !String.valueOf(shot[1]).contains("*Today") && !String.valueOf(shot[1]).contains("_whole_"));
        check("card: at most 64 px of text, whole lines (" + height + " px)", height <= 64.5);
        ThemePreview.save((Image) shot[0], "02-card-long");
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
