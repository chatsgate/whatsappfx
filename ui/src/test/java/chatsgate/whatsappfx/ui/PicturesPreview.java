package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.FakePics;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PicturesData.*;
import static chatsgate.whatsappfx.ui.chat.ComposeShots.focusSearch;
import static chatsgate.whatsappfx.ui.chat.ComposeShots.press;
import static chatsgate.whatsappfx.ui.chat.PictureShots.*;

/**
 * PRP 0019, Show pictures, over the made-up chats of {@link PicturesData} in a scratch home, light and dark, with a fake fetcher (no
 * connector, no network): the bar and its count, Shift+F8, a few at a time, the pictures in their bubbles at the size drawn (stickers
 * from WebP), gone, failed and too large marked, older messages fetched while on, a reload keeps them, Stop, the not-connected stop of
 * the real fetcher, "Always in this chat" stored and turned off again. Headless, run like {@link ThemePreview}.
 */
public final class PicturesPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static FakePics fake;

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/pictures-preview"));
        var accounts = PreviewData.open();
        var h = accounts.all().get(0);
        add(h);
        fake = new FakePics(chatsgate.whatsappfx.wire.Paths2.home().resolve("fake-media"));
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            realStop(h);
            photos(h, false);
            stop(h);
            always(h);
            photos(h, true);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    /** The app's own fetcher with no connector: nothing is fetched, and the bar and the status line say why. */
    static void realStop(Hub h) throws Exception {
        ChatShots.open(h, PHOTOS, 1180, 900);
        shiftF8(h);
        idle(h, 10);
        var bar = bar(h);
        check("not connected: the bar says so " + bar, bar.get(0).equals(true) && String.valueOf(bar.get(1)).endsWith(": WhatsApp is not connected"));
        check("not connected: the status line says so: " + status(h), status(h).equals("Pictures not downloaded: WhatsApp is not connected"));
        ChatShots.close(h);
        everywhere(fake);
    }

    static void photos(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, PHOTOS, 1180, 900);
        var bar = bar(h);
        check(t + ": the bar counts 7 not shown, the video and the one over the limit left out " + bar, bar.get(0).equals(true)
                && "7 pictures not shown · 1 over 50 MB".equals(bar.get(1)) && "Show pictures (7)".equals(bar.get(2)) && bar.get(3).equals(false));
        check(t + ": the bar's button and Always whole " + barFits(h), barFits(h).startsWith("fits"));
        check(t + ": a sticker is a card before " + drawn(h, "s1"), String.valueOf(drawn(h, "s1").get(6)).contains("Click to download"));
        scrollEnd(h);
        ThemePreview.save(card(h), "01-bar-" + t);
        ChatShots.size(h, 760, 700);
        check(t + ": narrowest window, 'Show pictures (7)' and Always whole " + barFits(h), barFits(h).startsWith("fits"));
        ThemePreview.save(card(h), "01b-bar-narrow-" + t);
        ChatShots.size(h, 1180, 900);
        var asked = fake.asked.size();
        fake.delayMs = 400;
        shiftF8(h);
        bar = bar(h);
        check(t + ": while they come: progress and Stop " + bar, String.valueOf(bar.get(1)).startsWith("Showing pictures: ") && "Stop".equals(bar.get(2)) && bar.get(4).equals(true));
        ThemePreview.save(card(h), "02-running-" + t);
        check(t + ": all done", idle(h, 20));
        fake.delayMs = 150;
        var got = pics(h);
        check(t + ": photos and stickers have their files, gone, failed marked, the big one and the video left " + got,
                Stream.of("a1", "a2", "s1", "s2", "a3").allMatch(id -> got.get(id).startsWith("file")) && "-|expired".equals(got.get("gone1"))
                        && "-|failed".equals(got.get("bad1")) && "-|null".equals(got.get("big1")) && "-|null".equals(got.get("v1")));
        var mine = fake.asked.subList(asked, fake.asked.size());
        check(t + ": fetched were the 7 only " + mine, new HashSet<>(mine).equals(Set.of("a1", "a2", "s1", "s2", "gone1", "bad1", "a3")));
        check(t + ": a few at a time, at most " + fake.most.get(), fake.most.get() >= 2 && fake.most.get() <= 3);
        check(t + ": status line: " + status(h), "5 pictures shown, 1 no longer on WhatsApp, 1 could not be downloaded (Shift+F8 tries again)".equals(status(h)));
        bar = bar(h);
        check(t + ": the bar offers to try the failed one again " + bar, bar.get(0).equals(true) && "1 picture not shown · 1 failed · 1 expired · 1 over 50 MB".equals(bar.get(1)) && "Try again (1)".equals(bar.get(2)));
        drawnChecks(h, t);
        ThemePreview.save(card(h), "03-shown-top-" + t);
        drawn(h, "gone1");
        ThemePreview.save(card(h), "04-marks-" + t);
        scrollEnd(h);
        ThemePreview.save(card(h), "05-shown-bottom-" + t);
        ChatShots.size(h, 760, 700);
        check(t + ": narrowest window, the bar still whole " + barFits(h), barFits(h).startsWith("fits"));
        ThemePreview.save(card(h), "06-narrow-" + t);
        ChatShots.size(h, 1180, 900);
        if (dark) { ChatShots.close(h); return; }
        older(h);
        idle(h, 10);
        var again = pics(h);
        check("older messages loaded while on are fetched too " + again, again.containsKey("old1") && again.get("old1").startsWith("file") && again.get("old2").startsWith("file"));
        focusSearch(h);
        press(h, KeyCode.F5, false, false);
        Thread.sleep(800);
        ChatShots.settle(h);
        check("F5 reloads from the index, the shown pictures stay " + pics(h), pics(h).get("a1").startsWith("file") && pics(h).get("s2").startsWith("file"));
        ChatShots.close(h);
    }

    static void drawnChecks(Hub h, String t) throws Exception {
        var a1 = drawn(h, "a1");
        check(t + ": a landscape photo decoded at the size drawn, not its 1200 px " + a1, (double) a1.get(0) > 100 && (double) a1.get(0) <= Math.ceil((double) a1.get(2)) + 1);
        var a2 = drawn(h, "a2");
        check(t + ": a portrait one too " + a2, (double) a2.get(1) > 100 && (double) a2.get(1) <= Math.ceil((double) a2.get(3)) + 1 && (double) a2.get(3) > (double) a2.get(2));
        var s1 = drawn(h, "s1");
        check(t + ": a lossless WebP sticker drawn at 180 px " + s1, "decoded".equals(s1.get(7)) && (double) s1.get(0) > 100 && (double) s1.get(0) <= 181 && "".equals(s1.get(6)));
        var s2 = drawn(h, "s2");
        check(t + ": a lossy WebP sticker drawn " + s2, "decoded".equals(s2.get(7)) && (double) s2.get(0) > 100);
        check(t + ": gone marked on its thumbnail " + drawn(h, "gone1"), "No longer on WhatsApp".equals(drawn(h, "gone1").get(4)));
        check(t + ": failed marked " + drawn(h, "bad1"), "Could not be downloaded".equals(drawn(h, "bad1").get(4)));
        check(t + ": over the limit marked " + drawn(h, "big1"), "Over the size limit".equals(drawn(h, "big1").get(4)));
        var v1 = drawn(h, "v1");
        check(t + ": the video unchanged: thumbnail and play sign, no mark " + v1, v1.get(5).equals(true) && "".equals(v1.get(4)));
        drawn(h, "a1");
    }

    /** Stop while they come: nothing more starts. */
    static void stop(Hub h) throws Exception {
        ChatShots.open(h, SLOW, 1180, 900);
        var before = fake.asked.size();
        shiftF8(h);
        for (var i = 0; i < 50 && fake.now.get() < 3; i++) Thread.sleep(100);
        check("Stop: three under way", fake.now.get() == 3);
        shiftF8(h);
        Thread.sleep(500);
        var bar = bar(h);
        check("Stop: nothing more started, none under way " + fake.asked.subList(before, fake.asked.size()), fake.asked.size() - before == 3 && fake.now.get() == 0 && !running(h));
        check("Stop: status " + status(h) + ", bar " + bar, status(h).startsWith("Stopped: 0 of 6") && "Show pictures (6)".equals(bar.get(2)));
        ChatShots.close(h);
    }

    /** Always in this chat: stored, fetched by itself when the chat opens, and turned off again from the chat's menu. */
    static void always(Hub h) throws Exception {
        ChatShots.open(h, ALWAYS, 1180, 900);
        check("always: off by default", bar(h).get(3).equals(false) && bar(h).get(0).equals(true));
        tickAlways(h, true);
        idle(h, 10);
        var file = alwaysFile(h);
        check("always: ticked, stored in " + file.getFileName(), Files.readAllLines(file).contains(ALWAYS) && pics(h).get("g1").startsWith("file"));
        ChatShots.close(h);
        var before = fake.asked.size();
        ChatShots.open(h, ALWAYS, 1180, 900);
        idle(h, 10);
        check("always: opened again, fetched without a key " + pics(h), fake.asked.size() - before == 3 && pics(h).get("g3").startsWith("file") && bar(h).get(3).equals(true));
        menuAlways(h, false);
        check("always: turned off from the menu", !Files.readAllLines(file).contains(ALWAYS));
        ChatShots.close(h);
        before = fake.asked.size();
        ChatShots.open(h, ALWAYS, 1180, 900);
        Thread.sleep(800);
        check("always off: nothing fetched by itself, the bar offers it " + bar(h), fake.asked.size() == before && "Show pictures (3)".equals(bar(h).get(2)));
        ChatShots.close(h);
    }

    static void shiftF8(Hub h) throws Exception {
        focusSearch(h);
        press(h, KeyCode.F8, true, false);
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
