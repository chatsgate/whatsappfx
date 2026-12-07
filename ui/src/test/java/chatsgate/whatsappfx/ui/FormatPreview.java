package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.FormatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;
import static chatsgate.whatsappfx.ui.chat.ComposeShots.*;

/**
 * PRP 0014: WhatsApp's formatting drawn in sent and received bubbles, and typed in the reply box (Shift+Enter in lists, Tab for a
 * sub-item, typed *bold*), over a made-up chat in a scratch home, light and dark, with pictures. Nothing is sent. Headless, run like
 * {@link ThemePreview}.
 */
public final class FormatPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final String FMT = person("15550100009");
    static final String MARKS = "*Bold*, _italic_, ~strike~, ```monospace``` and `inline code`. snake_case_name, 2*3*4 and 5 * 3 stay as typed.",
            LIST = "Shopping for *Saturday*:\n- milk\n- eggs 🥚\n  - brown ones\n- ~bread~\n1. first\n2. second _item_\n10. tenth",
            QUOTE = "> Meet at the clock tower at 9:15?\n> Bring the maps\nYes, _see you_ there 👍",
            CODE = "```\nint total = a*b*c;\nprint(total_sum)\n```",
            LINKS = "Link https://example.org/a_b_c?x=1 and *https://example.org/bold* here",
            LONG = "A long message with *a bold part that keeps going and going so that it has to wrap over several lines of the bubble* and then _italic words_ after it, and a very long word: Pneumonoultramicroscopicsilicovolcanoconiosis_and_more_words_joined.",
            SCRIPTS = "नमस्ते *दोस्त*, _कैसे_ हो? 🙏", RTL = "مرحبا *صديقي*";

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/format-preview"));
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
            System.out.println("      italic face: " + FormatShots.italicFace());
            for (var dark : new boolean[]{false, true}) { bubbles(h, dark); box(h, dark); }
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void add(Hub h) {
        var t = LocalDate.now().atTime(8, 0).atZone(ZoneId.systemDefault()).toEpochSecond();
        chat(h, FMT, "Formatting", 0, t + 900);
        String[] texts = {MARKS, LIST, QUOTE, CODE, LINKS, LONG, SCRIPTS, RTL};
        for (var i = 0; i < texts.length; i++) msg(h, FMT, "f" + i, i % 3 == 2, t + i * 60L, texts[i], i % 3 == 2 ? null : "Lena");
    }

    static void bubbles(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, FMT, 1180, 900);
        FormatShots.show(h, "Bold");
        var marks = FormatShots.pieces(h, "Bold");
        check(t + ": bold, struck, monospace drawn " + marks, marks.contains("Bold|b") && marks.contains("strike|s") && marks.contains("monospace|m"));
        check(t + ": italic drawn italic (" + marks.stream().filter(s -> s.startsWith("italic")).toList() + ")", marks.contains("italic|i"));
        check(t + ": inline code on its chip", marks.contains("inline code|c"));
        check(t + ": no marker left on screen: " + FormatShots.drawn(h, "Bold"), !FormatShots.drawn(h, "Bold").contains("*Bold") && !FormatShots.drawn(h, "Bold").contains("_italic_"));
        check(t + ": snake_case_name and 2*3*4 stay as typed", FormatShots.drawn(h, "Bold").contains("snake_case_name, 2*3*4 and 5 * 3"));
        ThemePreview.save(ChatShots.snap(h), "01-bubbles-top-" + t);
        FormatShots.show(h, "Shopping");
        var list = FormatShots.drawn(h, "Shopping");
        check(t + ": a list with bullets and numbers, no dashes: " + list.replace("\n", "\\n"), list.contains("•milk") && list.contains("•brown ones") && list.contains("10.tenth") && !list.contains("- milk"));
        check(t + ": a quote behind its bar", FormatShots.count(h, "Meet at the clock", "wa-quote-bar") == 1);
        check(t + ": a ``` block on its tint", FormatShots.count(h, "int total", "wa-code-block") == 1);
        FormatShots.show(h, "A long message");
        var links = FormatShots.pieces(h, "Link https");
        check(t + ": links whole, the bold one bold " + links, links.contains("https://example.org/a_b_c?x=1|") && links.contains("https://example.org/bold|b"));
        ThemePreview.save(ChatShots.snap(h), "02-bubbles-bottom-" + t);
        ChatShots.close(h);
    }

    static void box(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ChatShots.open(h, FMT, 1180, 900);
        focusBox(h);
        type(h, "- milk");
        press(h, KeyCode.ENTER, true, false);
        type(h, "eggs");
        press(h, KeyCode.ENTER, true, false);
        press(h, KeyCode.TAB, false, false);
        type(h, "brown");
        press(h, KeyCode.ENTER, true, false);
        press(h, KeyCode.TAB, true, false);
        type(h, "bread");
        check(t + ": Shift+Enter in a list did not send, the box holds the list", focused(h) && !empty(h));
        ThemePreview.save(writeArea(h), "03-box-list-" + t);
        press(h, KeyCode.ENTER, true, false);
        press(h, KeyCode.ENTER, true, false);
        type(h, "That is *all*");
        var sent = outgoing(h);
        check(t + ": Shift+Enter makes items, Tab a sub-item, Shift+Tab back, an empty item leaves, *all* typed bold: " + sent.replace("\n", "\\n"),
                "- milk\n- eggs\n  - brown\n- bread\nThat is *all*".equals(sent));
        ThemePreview.save(writeArea(h), "04-box-list-done-" + t);
        clear(h);
        type(h, "1. one");
        press(h, KeyCode.ENTER, true, false);
        type(h, "two");
        press(h, KeyCode.ENTER, true, false);
        press(h, KeyCode.ENTER, true, false);
        type(h, "done");
        check(t + ": numbered: " + outgoing(h).replace("\n", "\\n"), "1. one\n2. two\ndone".equals(outgoing(h)));
        clear(h);
        type(h, "Steps:");
        press(h, KeyCode.ENTER, true, false);
        type(h, "- first");
        press(h, KeyCode.ENTER, true, false);
        type(h, "second");
        press(h, KeyCode.ENTER, true, false);
        press(h, KeyCode.ENTER, true, false); // on the empty "- " line: the marker goes, the list ends
        type(h, "> quoted");
        press(h, KeyCode.ENTER, true, false);
        type(h, "more");
        check(t + ": a typed '- ' line and a '> ' line go on with their marker: " + outgoing(h).replace("\n", "\\n"), "Steps:\n- first\n- second\n> quoted\n> more".equals(outgoing(h)));
        clear(h);
        type(h, "*bold* _it_ ~st~ `code` ```mono``` snake_case 2*3");
        check(t + ": typed WhatsApp marks: " + outgoing(h), "*bold* _it_ ~st~ ```code``` ```mono``` snake_case 2*3".equals(outgoing(h)));
        ThemePreview.save(writeArea(h), "05-box-marks-" + t);
        press(h, KeyCode.TAB, false, false);
        check(t + ": Tab outside a list moves on from the box", !focused(h));
        clear(h);
        ChatShots.close(h);
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
