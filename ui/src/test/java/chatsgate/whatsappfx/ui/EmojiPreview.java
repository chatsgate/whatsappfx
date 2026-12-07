package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.EmojiShots;
import chatsgate.whatsappfx.ui.chat.FormatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import chatsgate.whatsappfx.wire.Paths2;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;
import static chatsgate.whatsappfx.ui.chat.ComposeShots.*;

/**
 * PRP 0016: emoji drawn in colour in bubbles, reactions and the chat list; the smiley in the pill is live and F12 opens the panel:
 * search, arrows, Enter puts the emoji in the box at the caret, PgDn changes the category, Esc closes and gives the box back, the
 * recent ones are kept. Light and dark, pictures. Nothing is sent. Headless, like {@link ThemePreview}.
 */
public final class EmojiPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final String PARTY = "🎉🎉 Party at 8 🎂🎈 bring 🍕 and 🥤 👍🏽 🇮🇳 👨‍👩‍👧 ❤️ 🙏";

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/emoji-preview"));
        var accounts = PreviewData.open();
        var h = accounts.all().get(0);
        PreviewChats.add(h);
        FormatPreview.add(h);
        one(h, "15550100012", "Party", 0, LocalDate.now().atTime(11, 30).atZone(ZoneId.systemDefault()).toEpochSecond(), PARTY, false);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) run(h, dark);
            delete(h);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void run(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, person("15550100012"), 1180, 860);
        for (var i = 0; i < 10 && EmojiShots.listPictures(h) == 0; i++) ChatShots.settle(h);
        var pics = EmojiShots.pictures(h, "Party at 8");
        check(t + ": the bubble draws its emoji as colour pictures (" + pics + " of 11)", pics == 11);
        check(t + ": the chat list's last lines too (" + EmojiShots.listPictures(h) + ")", EmojiShots.listPictures(h) > 3);
        check(t + ": the smiley in the pill is live: " + EmojiShots.button(h), EmojiShots.button(h).startsWith("1.0 Emoji (F12)"));
        ThemePreview.save(ChatShots.snap(h), "01-colour-" + t);
        focusBox(h);
        type(h, "Hello ");
        press(h, KeyCode.F12, false, false);
        check(t + ": F12 opens the panel, its search box takes the keys", EmojiShots.open(h) && EmojiShots.searchFocused(h));
        check(t + ": emoji to choose from (the recent ones once there are some): " + EmojiShots.grid(h), Integer.parseInt(EmojiShots.grid(h).split(" ")[0]) > 0);
        ThemePreview.save(ChatShots.snap(h), "02-panel-" + t);
        type(h, "folded hands");
        check(t + ": typing searches: " + EmojiShots.grid(h), EmojiShots.grid(h).contains("🙏"));
        press(h, KeyCode.ENTER, false, false);
        check(t + ": Enter puts it in the box, the panel stays: " + outgoing(h), outgoing(h).equals("Hello 🙏") && EmojiShots.open(h));
        ThemePreview.save(ChatShots.snap(h), "03-search-" + t);
        EmojiShots.clearSearch(h);
        press(h, KeyCode.PAGE_DOWN, false, false);
        var before = EmojiShots.grid(h);
        press(h, KeyCode.RIGHT, false, false);
        press(h, KeyCode.DOWN, false, false);
        var after = EmojiShots.grid(h);
        check(t + ": PgDn changes the category, the arrows move (" + before + " -> " + after + ")", !before.equals(after));
        press(h, KeyCode.ENTER, false, false);
        check(t + ": the second one goes after the first: " + outgoing(h), outgoing(h).startsWith("Hello 🙏") && outgoing(h).codePointCount(0, outgoing(h).length()) > 7);
        press(h, KeyCode.ESCAPE, false, false);
        check(t + ": Esc closes the panel and gives the box back", !EmojiShots.open(h) && focused(h));
        var recent = Paths2.home().resolve("emoji-recent.txt");
        Thread.sleep(300);
        check(t + ": recent ones kept in " + recent.getFileName(), Files.exists(recent) && Files.readString(recent).contains("🙏"));
        EmojiShots.clickButton(h);
        check(t + ": the smiley opens it too: " + EmojiShots.grid(h), EmojiShots.open(h) && !EmojiShots.grid(h).startsWith("0 "));
        press(h, KeyCode.F12, false, false);
        check(t + ": F12 again closes it", !EmojiShots.open(h));
        clear(h);
        ChatShots.close(h);
    }

    /** Delete for everyone: offered on our own recent message only; with no connector behind the app the refusal is shown and the message stays. */
    static void delete(Hub h) throws Exception {
        ChatShots.open(h, FormatPreview.FMT, 1180, 860);
        var mine = chatsgate.whatsappfx.ui.chat.DeleteShots.menuIfRecent(h, "Meet at the clock");
        check("delete: offered on our own message sent a minute ago: " + mine, mine.contains("Delete for everyone…"));
        var old = chatsgate.whatsappfx.ui.chat.DeleteShots.menu(h, "Meet at the clock");
        var age = (System.currentTimeMillis() / 1000 - LocalDate.now().atTime(8, 2).atZone(ZoneId.systemDefault()).toEpochSecond()) / 3600.0;
        check("delete: offered on it as sent today (" + Math.round(age) + " h ago, the limit is 60 h): " + old, old.contains("Delete for everyone…") == age < 60);
        var theirs = chatsgate.whatsappfx.ui.chat.DeleteShots.menu(h, "Bold");
        check("delete: never on someone else's message: " + theirs, !theirs.contains("Delete for everyone…"));
        var refused = chatsgate.whatsappfx.ui.chat.DeleteShots.refused(h, "Meet at the clock");
        check("delete: a refusal is shown and the message stays: " + refused, refused.contains("FAILED") && refused.endsWith("still there: true"));
        ChatShots.close(h);
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
