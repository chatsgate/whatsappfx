package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.call.CallShots;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.notify.CardShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.image.Image;
import littlejlib.vertbar.VertBar;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import module java.base;

/**
 * PRP 0010 and 000Z: every window of the app in the approved look, light and dark, over made-up data in a scratch home, saved as
 * pictures, with checks: the bar's icon, title and three buttons stay at the same place from the window's top-left corner at
 * every frame thickness (0 to 16 px), only the chat card moves; the window title follows the number; the theme switches live.
 * Headless, with the JavaFX 26 jars and preview on:
 * {@code WHATSAPPFX_HOME=<scratch> java -Dglass.platform=Headless -Dprism.order=sw -Djavafx.enablePreview=true -cp <ui test classpath, JavaFX 26> chatsgate.whatsappfx.ui.ThemePreview <folder>}
 */
public final class ThemePreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final int[] THICKNESS = {0, 4, 8, 12, 16};
    static final String ASHA = "15550100001@s.whatsapp.net", RAVI = "15550100002@s.whatsapp.net";
    static Path out;

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/theme-preview"));
        var accounts = PreviewData.open();
        var personal = accounts.all().get(0);
        var work = accounts.all().get(1);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) themed(dark, personal, work);
            liveSwitch(personal);
            oneNumber(accounts, personal, work);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void themed(boolean dark, Hub personal, Hub work) throws Exception {
        var t = dark ? "dark" : "light";
        fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(personal, ASHA, 1200, 720);
        check(t + ": two numbers, so the title names this one", ChatShots.titles(personal).equals(List.of("WhatsappFx - Personal", "WhatsappFx - Personal")));
        check(t + ": both numbers on the rail", ChatShots.badges(personal) == 2);
        save(ChatShots.snap(personal), "01-chat-" + t);
        fixedBar(personal, t + " 1200 px");
        ChatShots.open(work, RAVI, 1200, 720);
        check(t + ": Work's window is titled for Work", ChatShots.titles(work).getFirst().equals("WhatsappFx - Work"));
        save(side(ChatShots.snap(personal), ChatShots.snap(work)), "02-two-numbers-" + t);
        ChatShots.close(work);
        ChatShots.size(personal, 760, 540);
        check(t + ": narrow window keeps the whole title", ChatShots.titleShown(personal));
        check(t + ": narrow window: the list column at its minimum, 365 px", Math.abs(ChatShots.strip(personal).getWidth() - 365) < 1.5);
        save(ChatShots.snap(personal), "03-narrow-" + t);
        fixedBar(personal, t + " 760 px");
        ChatShots.close(personal);
        settings(personal, t);
        save(fx(() -> CardShots.stack(personal, work)), "05-cards-" + t);
        save(CallShots.talking("theme-" + t), "06-call-" + t);
        save(fx(() -> tray(personal, work)), "07-tray-" + t);
    }

    /** The icon, the title and the buttons measured at every thickness: never moved; the card moved by exactly the thickness. */
    static void fixedBar(Hub hub, String where) throws Exception {
        Map<String, Bounds> first = null;
        for (var t : THICKNESS) {
            ChatShots.thickness(hub, t);
            var bar = ChatShots.bar(hub);
            var strip = ChatShots.strip(hub);
            var card = ChatShots.card(hub);
            if (first == null) {
                first = bar;
                var icon = bar.get("icon");
                check(where + ": icon 28 x 28 at (8, 8)", near(icon.getMinX(), 8) && near(icon.getMinY(), 8) && near(icon.getWidth(), 28) && near(icon.getHeight(), 28));
                check(where + ": title starts at x 44", near(bar.get("title").getMinX(), 44));
                check(where + ": close at the top right of the list column", near(bar.get("close").getMaxX(), strip.getMaxX()) && near(bar.get("close").getMinY(), 0));
                check(where + ": buttons 32 x 30 in a row", inRow(bar));
                System.out.println("      " + where + ": " + describe(bar) + "  column " + strip.getWidth());
            }
            for (var k : ChatShots.BAR) check(where + ", frame " + t + " px: " + k + " did not move", same(first.get(k), bar.get(k)));
            check(where + ", frame " + t + " px: the card is inset by it", near(card.getMinX(), strip.getMaxX() + t) && near(card.getMinY(), t));
        }
        ChatShots.thickness(hub, 8);
    }

    static void settings(Hub hub, String t) throws Exception {
        fx(() -> { SettingsWindow.show(hub); var w = SettingsWindow.window(hub); w.stage.setWidth(980); w.stage.setHeight(660); w.choose(SettingsWindow.Section.GENERAL); return null; });
        Thread.sleep(300);
        check(t + ": General has the theme switch on F6", fx(() -> SettingsWindow.window(hub).acts.stream().anyMatch(a -> a.key() == javafx.scene.input.KeyCode.F6 && a.label().startsWith("Dark"))));
        save(fx(() -> { var r = SettingsWindow.window(hub).stage.getScene(); r.getRoot().applyCss(); r.getRoot().layout(); return r.snapshot(null); }), "04-settings-general-" + t);
        fx(() -> { SettingsWindow.window(hub).choose(SettingsWindow.Section.ABOUT); return null; });
        check(t + ": About checks for updates on F5", fx(() -> SettingsWindow.window(hub).acts.stream().anyMatch(a -> a.key() == javafx.scene.input.KeyCode.F5 && a.label().contains("updates"))));
        fx(() -> { SettingsWindow.window(hub).stage.hide(); return null; });
    }

    /** FX thread: the tray menu as Tray fills it for two numbers. */
    static Image tray(Hub personal, Hub work) {
        var theme = Tray.item("Theme", Theme::toggle);
        theme.setUserData(TrayCard.THEME);
        List<MenuItem> items = List.of(Tray.item("Open all chats", () -> {}), Tray.dot(Tray.item("Open  Personal", () -> {}), personal), Tray.dot(Tray.item("Open  Work", () -> {}), work),
                Tray.item("Settings  -  Personal…", () -> {}), Tray.item("Settings  -  Work…", () -> {}), Tray.item("Add another number…", () -> {}), new SeparatorMenuItem(),
                theme, Tray.item("Command-line access…", () -> {}), Tray.item("Sound for new messages: on", () -> {}), Tray.item("Ring for incoming calls: on", () -> {}),
                Tray.item("Check for updates", () -> {}), new SeparatorMenuItem(), Tray.item("Quit WhatsappFx (stops receiving)", () -> {}));
        var card = new TrayCard(App.BRAND.icon(), App.BRAND.product(), personal::colour, () -> "Personal online  ·  Work online", () -> items);
        card.show(700, 640);
        card.select(6);
        card.root.applyCss();
        card.root.layout();
        var img = card.stage.getScene().snapshot(null);
        card.close();
        return img;
    }

    /** Light to dark while the window is open: the root takes the dark wash at once, nothing reopened. */
    static void liveSwitch(Hub hub) throws Exception {
        fx(() -> { Theme.preview(false, 8); return null; });
        ChatShots.open(hub, ASHA, 1200, 720);
        var light = ChatShots.rootStyle(hub);
        fx(() -> { Theme.set(true); return null; });
        var dark = ChatShots.rootStyle(hub);
        check("switch: light wash before", light.contains("-wa-frame: " + Theme.roles(hub.colour(), false).get("wash")));
        check("switch: dark wash after, in the same window", dark.contains("-wa-frame: " + Theme.roles(hub.colour(), true).get("wash")));
        fx(() -> { Theme.set(false); return null; });
        for (var t : new int[]{0, 16}) { ChatShots.thickness(hub, t); save(ChatShots.snap(hub), "08-frame-" + t + "px-light"); }
        ChatShots.close(hub);
    }

    /** With one number left the title is just WhatsappFx and the rail shows no numbers. */
    static void oneNumber(chatsgate.whatsappfx.daemon.Accounts accounts, Hub personal, Hub work) throws Exception {
        accounts.remove(work);
        ChatShots.open(personal, ASHA, 1200, 720);
        fx(() -> { Look.restyle(personal); return null; });
        check("one number: title WhatsappFx", ChatShots.titles(personal).equals(List.of("WhatsappFx", "WhatsappFx")));
        check("one number: no number badges", ChatShots.badges(personal) == 0);
        save(ChatShots.snap(personal), "09-one-number-light");
        ChatShots.close(personal);
    }

    static boolean inRow(Map<String, Bounds> bar) {
        var m = bar.get("minimise"); var x = bar.get("maximise"); var c = bar.get("close");
        for (var b : List.of(m, x, c)) if (!near(b.getWidth(), 32) || !near(b.getHeight(), 30) || !near(b.getMinY(), 0)) return false;
        return near(m.getMaxX(), x.getMinX()) && near(x.getMaxX(), c.getMinX());
    }

    static boolean near(double a, double b) { return Math.abs(a - b) < 0.6; }

    static boolean same(Bounds a, Bounds b) { return near(a.getMinX(), b.getMinX()) && near(a.getMinY(), b.getMinY()) && near(a.getWidth(), b.getWidth()) && near(a.getHeight(), b.getHeight()); }

    static String describe(Map<String, Bounds> bar) {
        var sb = new StringBuilder();
        bar.forEach((k, b) -> sb.append(k).append(" ").append(Math.round(b.getMinX())).append(",").append(Math.round(b.getMinY())).append(" ").append(Math.round(b.getWidth())).append("x").append(Math.round(b.getHeight())).append("  "));
        return sb.toString();
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) FAILED.add(what);
    }

    static BufferedImage buffered(Image img) {
        var w = (int) img.getWidth();
        var h = (int) img.getHeight();
        var b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (var y = 0; y < h; y++) for (var x = 0; x < w; x++) b.setRGB(x, y, px.getArgb(x, y));
        return b;
    }

    static BufferedImage side(Image a, Image b) {
        var x = buffered(a);
        var y = buffered(b);
        var out = new BufferedImage(x.getWidth() + y.getWidth() + 16, Math.max(x.getHeight(), y.getHeight()), BufferedImage.TYPE_INT_ARGB);
        var g = out.createGraphics();
        g.setColor(new java.awt.Color(0x5f7690));
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(x, 0, 0, null);
        g.drawImage(y, x.getWidth() + 16, 0, null);
        g.dispose();
        return out;
    }

    static void save(Image img, String name) throws IOException { save(buffered(img), name); }

    static void save(BufferedImage img, String name) throws IOException {
        ImageIO.write(img, "png", out.resolve(name + ".png").toFile());
        System.out.println("      picture " + name + ".png");
    }

    static <T> T fx(Callable<T> c) throws Exception {
        var task = new FutureTask<>(c);
        Platform.runLater(task);
        return task.get(120, TimeUnit.SECONDS);
    }
}
