package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.FormatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import littlejlib.vertbar.VertBar;
import prosefx.view.DocView;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ComposeShots.*;

/**
 * PRP 0015: the reply box grows with what is typed and with dictation's words still arriving (put there through the editor's own
 * {@code setInterimAtCaret}, as the writer does; the microphone is never opened), stops at its limit with the newest words in view,
 * shrinks back; long input and long messages wrap at narrow and wide windows. Headless, run like {@link ThemePreview}.
 */
public final class GrowPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final String WORDS = "so the words keep coming while I speak and the box should grow with them line by line ";
    static final String WIDE = "A long line typed in one go without pressing Enter at all, with a long address https://example.org/a/very/long/path/that/goes/on/and/on/and/on?with=parameters&and=more and a long word Pneumonoultramicroscopicsilicovolcanoconiosis_and_more_words_joined_together at the end.";

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/grow-preview"));
        var accounts = PreviewData.open();
        var h = accounts.all().get(0);
        PreviewChats.add(h);
        FormatPreview.add(h);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) dictation(h, dark);
            for (var width : new int[]{780, 1180, 1600}) wrapping(h, width);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static DocView view(Hub h) throws Exception {
        return ThemePreview.fx(() -> (DocView) composeNode(h).lookup(".pm-view"));
    }

    static void interim(Hub h, String text) throws Exception {
        var v = view(h);
        ThemePreview.fx(() -> { v.setInterimAtCaret(text); return null; });
        for (var i = 0; i < 4; i++) ChatShots.settle(h);
    }

    /** The words in progress against the box: how far their bottom is above the box's bottom (negative: cut off), or NaN when not shown. */
    static double wordsInside(Hub h) throws Exception {
        var v = view(h);
        return ThemePreview.fx(() -> {
            var label = v.lookup(".pm-interim-caret");
            if (label == null || !label.isVisible()) return Double.NaN;
            Bounds l = label.localToScene(label.getBoundsInLocal()), box = v.localToScene(v.getLayoutBounds());
            return box.getMaxY() - l.getMaxY();
        });
    }

    static void dictation(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, FormatPreview.FMT, 1180, 860);
        focusBox(h);
        type(h, "Dictating:");
        var one = height(h);
        interim(h, WORDS.repeat(2).strip());
        var two = height(h);
        var in2 = wordsInside(h);
        check(t + ": the box grows with words still arriving (" + one + " -> " + two + " px), and they are inside it (" + in2 + ")", two > one + 15 && in2 >= -1);
        ThemePreview.save(writeArea(h), "01-interim-growing-" + t);
        interim(h, WORDS.repeat(9).strip());
        var three = height(h);
        var in3 = wordsInside(h);
        check(t + ": at its limit (" + three + " px) the newest words are in view (" + in3 + ")", Math.abs(three - 168) < 1 && in3 >= -1);
        ThemePreview.save(writeArea(h), "02-interim-at-limit-" + t);
        interim(h, "");
        check(t + ": back to one line when the words in progress go (" + height(h) + " px)", Math.abs(height(h) - one) < 1);
        var v = view(h);
        ThemePreview.fx(() -> { v.insertCommitted(WORDS.repeat(2).strip()); return null; });
        ChatShots.settle(h);
        check(t + ": committed words grow it as typed text does (" + height(h) + " px)", height(h) > one + 15);
        clear(h);
        check(t + ": cleared: one line again", Math.abs(height(h) - one) < 1);
        ChatShots.close(h);
    }

    static void wrapping(Hub h, int width) throws Exception {
        ThemePreview.fx(() -> { Theme.preview(false, 8); return null; });
        ChatShots.open(h, FormatPreview.FMT, width, 860);
        draft(h, FormatPreview.FMT, WIDE);
        var fit = ThemePreview.fx(() -> {
            var w = composeNode(h);
            var pill = pill(h);
            var doc = w.lookup(".pm-doc");
            Bounds p = pill.localToScene(pill.getLayoutBounds()), d = doc.localToScene(doc.getLayoutBounds());
            return new double[]{p.getMaxX() - d.getMaxX(), d.getWidth()};
        });
        check(width + " px: the typed line wraps inside the pill (" + Math.round(fit[0]) + " px to spare, text " + Math.round(fit[1]) + " px wide; box " + height(h) + " px)", fit[0] >= 0 && height(h) > 60);
        FormatShots.show(h, "A long message");
        var b = FormatShots.bubbleFit(h, "A long message");
        check(width + " px: a long message wraps inside its bubble (" + Math.round(b[0]) + " px to the list's edge, bubble " + Math.round(b[1]) + " px, text ends " + Math.round(b[2]) + " px inside it)", b[0] >= 0 && b[2] >= 0);
        ThemePreview.save(ChatShots.snap(h), "03-wrap-" + width);
        clear(h);
        ChatShots.close(h);
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
