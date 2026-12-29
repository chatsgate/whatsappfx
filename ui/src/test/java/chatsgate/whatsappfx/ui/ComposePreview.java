package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ComposeShots.*;

/**
 * PRP 0012: the reply box (prosefx's editor with dictation) in the chats window over made-up chats ({@link PreviewChats}) in a scratch
 * home, light and dark, as pictures, with checks: it is the editor and not the fallback; the tools row has the marks and the writer's
 * dictation and spelling, and no reading aloud; it is one line when empty, grows with a draft and stops at its limit; a WhatsApp draft
 * comes back out unchanged; typed text, Shift+Enter and Ctrl+B make WhatsApp text; F3 from the list goes to the box; Esc goes back;
 * a theme switch reaches the editor. Nothing is sent and dictation is never started (no microphone, no network). Headless, run like
 * {@link ThemePreview}.
 */
public final class ComposePreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final String DRAFT = "*Shopping* for _Saturday_:\n- milk\n- eggs 🥚\n- ~bread~\n\nSee you at 9 at the ```clock tower```, Meera_K";

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/compose-preview"));
        var accounts = PreviewData.open();
        var personal = accounts.all().get(0);
        PreviewChats.add(personal);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) shots(personal, dark);
            themeSwitch(personal);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void shots(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, PreviewChats.TRIP, 1180, 860);
        check(t + ": the editor, not the fallback", "RichCompose".equals(kind(h)));
        var tools = texts(h, "compose-tools");
        check(t + ": keys hidden: dictation and spelling in the tools row without their keys " + tools, tools.contains("Dictate") && tools.contains("Check spelling"));
        ThemePreview.fx(() -> { Keys.preview(true); return null; });
        var named = texts(h, "compose-tools");
        check(t + ": keys shown: dictation on F3 in the tools row " + named, named.stream().anyMatch(s -> s.startsWith("F3 ")));
        check(t + ": keys shown: spelling on Shift+F7", named.stream().anyMatch(s -> s.startsWith("Shift+F7")));
        ThemePreview.fx(() -> { Keys.preview(false); return null; });
        check(t + ": the speech service menu", tools.contains("Speech"));
        check(t + ": no reading aloud (F9 is the WhatsApp app here)", tools.stream().noneMatch(s -> s.startsWith("F9")));
        check(t + ": the keys line says F3 writes and dictates", texts(h, "fkeys").contains("Write, dictate"));
        var one = height(h);
        check(t + ": one line when empty (" + one + " px)", one >= 24 && one <= 44 && empty(h));
        ThemePreview.save(writeArea(h), "01-empty-" + t);

        draft(h, PreviewChats.TRIP, DRAFT);
        check(t + ": a WhatsApp draft goes back out unchanged", DRAFT.equals(outgoing(h)));
        check(t + ": the draft is shown formatted (bold, list)", draftText(h).contains("**Shopping**") && draftText(h).contains("- milk"));
        var grown = height(h);
        check(t + ": grows with the draft (" + grown + " px)", grown > one + 60 && !empty(h));
        var below = sendBelowEditor(h);
        check(t + ": the icons stay at the bottom of a grown box (send ends " + below + " px from the editor's foot)", Math.abs(below) <= 10);
        ThemePreview.save(writeArea(h), "02-draft-" + t);
        ThemePreview.save(ChatShots.snap(h), "03-window-draft-" + t);

        draft(h, PreviewChats.TRIP, String.join("\n", Collections.nCopies(30, "a line of a long message")));
        check(t + ": stops growing at its limit (" + height(h) + " px)", Math.abs(height(h) - 168) < 1);
        ThemePreview.save(writeArea(h), "04-long-" + t);

        clear(h);
        check(t + ": back to one line when cleared", Math.abs(height(h) - one) < 1 && empty(h));
        typing(h, t);
        ChatShots.close(h);
    }

    static void typing(Hub h, String t) throws Exception {
        focusSearch(h);
        press(h, KeyCode.F3, false, false);
        check(t + ": F3 from the chat list goes to the box", focused(h));
        type(h, "Hi Asha");
        press(h, KeyCode.ENTER, true, false);
        type(h, "see you ");
        press(h, KeyCode.B, false, true);
        type(h, "now");
        press(h, KeyCode.B, false, true);
        type(h, ", snake_case and 5 * 3 stay");
        var sent = outgoing(h);
        check(t + ": typed, Shift+Enter, Ctrl+B make WhatsApp text: " + sent.replace("\n", "\\n"), "Hi Asha\nsee you *now*, snake_case and 5 * 3 stay".equals(sent));
        check(t + ": still in the box after Shift+Enter (not sent)", focused(h) && !empty(h));
        ThemePreview.save(writeArea(h), "05-typed-" + t);
        // typing into a cleared box once left an empty paragraph under the text (the caret was put before the paragraph)
        var typed = blocks(h);
        var typedHeight = height(h);
        draft(h, PreviewChats.TRIP, "Hi Asha\nsee you *now*, snake_case and 5 * 3 stay");
        check(t + ": two typed lines are as tall as the same two lines set as a draft (" + typedHeight + " / " + height(h) + " px; " + typed + ")", Math.abs(typedHeight - height(h)) < 1);
        focusBox(h);
        press(h, KeyCode.ESCAPE, false, false);
        check(t + ": Esc goes from the box to the search", searchFocused(h));
        clear(h);
    }

    static void themeSwitch(Hub h) throws Exception {
        ThemePreview.fx(() -> { Theme.preview(false, 8); return null; });
        ChatShots.open(h, PreviewChats.TRIP, 1180, 860);
        var light = editorColour(h, "text");
        ThemePreview.fx(() -> { Theme.set(true); return null; });
        ChatShots.settle(h);
        var dark = editorColour(h, "text");
        check("theme switch reaches the editor (" + light + " -> " + dark + ")", light != null && dark != null && !light.equals(dark)
                && dark.equals(Theme.roles(h.colour(), true).get("text")));
        ChatShots.close(h);
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
