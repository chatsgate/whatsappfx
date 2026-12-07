package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ComposeShots.*;
import static chatsgate.whatsappfx.ui.chat.VoiceShots.*;

/**
 * PRP 0017: the microphone of the write pill records a WhatsApp voice message, in the chats window over made-up chats in a scratch home,
 * light and dark, with pictures. A MADE-UP microphone and a stand-in send are put in first: the real microphone is never opened and
 * nothing is sent. Checks: the microphone shows only when there is nothing to send; Shift+F3 and a click record; the pill shows the time
 * and the level; Enter and the send arrow send it with its length and 64 bars, as a reply when one was under way; Esc, another chat and
 * closing the window delete it; under a second is not sent; a failed send keeps it for Enter to try again; the real send with no
 * connector fails cleanly; files waiting refuse it; F3 does not start dictation over it. Headless, run like {@link ThemePreview}.
 */
public final class VoicePreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/voice-preview"));
        var accounts = PreviewData.open();
        var personal = accounts.all().get(0);
        PreviewChats.add(personal);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) run(personal, dark);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        check("the made-up microphone was the only one used (" + MICS.size() + " opened, all closed)", !MICS.isEmpty() && MICS.stream().allMatch(m -> m.closed));
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void run(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, PreviewChats.TRIP, 1180, 860);
        fake(h);
        check(t + ": empty box: the microphone, not the send arrow", micShown(h) && !sendShown(h));
        check(t + ": the microphone says its key: " + micTip(h), micTip(h).contains("Shift+F3"));
        focusBox(h);
        type(h, "hello");
        check(t + ": with text: the send arrow, not the microphone", sendShown(h) && !micShown(h));
        clear(h);
        ThemePreview.save(writeArea(h), "01-mic-" + t);
        // dictation's words in progress are not in the text yet: while it runs, the button must be Send (it stops dictation), not the microphone
        var found = dictationLooksOn(h, true);
        check(t + ": while dictation runs: the send arrow, not the microphone (stop button found: " + found + ")", found && sendShown(h) && !micShown(h));
        dictationLooksOn(h, false);
        check(t + ": dictation over: the microphone again", micShown(h) && !sendShown(h));

        focusBox(h);
        press(h, KeyCode.F3, true, false);
        var mics = MICS.size();
        check(t + ": Shift+F3 records, from the made-up microphone", active(h) && mics > 0);
        check(t + ": the pill shows the recording, the box and its tools are away", barShown(h) && !boxShown(h) && toolsOff(h) && sendShown(h) && !micShown(h));
        Thread.sleep(1600);
        ChatShots.settle(h);
        check(t + ": the time runs (" + time(h) + ") and the level moves (" + level(h) + " px)", !"0:00".equals(time(h)) && level(h) > 4);
        ThemePreview.save(writeArea(h), "02-recording-" + t);
        press(h, KeyCode.F3, false, false);
        check(t + ": F3 while recording does not start dictation: " + status(h), active(h) && !dictating(h) && status(h).contains("being recorded"));
        type(h, "abc");
        var file = file(h);
        var before = SENT.size();
        press(h, KeyCode.ENTER, false, false);
        until(() -> SENT.size() > before && !active(h));
        var s = SENT.getLast();
        check(t + ": Enter sends it to the open chat with its length and 64 bars: " + s, s.jid().equals(PreviewChats.TRIP) && s.fileThere() && s.seconds() >= 1 && s.bars() == 64 && s.quoteId() == null);
        check(t + ": after sending: the file is gone, the box is back and has the keys", !Files.exists(file) && boxShown(h) && !barShown(h) && focused(h) && micShown(h));
        check(t + ": letters typed while recording did not go into the hidden box", empty(h));
        check(t + ": the status says it went: " + status(h), status(h).contains("sent"));

        var id = reply(h, "Works for me");
        click(h, true);
        check(t + ": a click on the microphone records", active(h));
        Thread.sleep(1300);
        click(h, false);
        until(() -> SENT.size() > before + 1 && !active(h));
        check(t + ": the send arrow sends it as a reply to " + id + ": " + SENT.getLast(), id.equals(SENT.getLast().quoteId()) && !replying(h));

        press(h, KeyCode.F3, true, false);
        Thread.sleep(500);
        file = file(h);
        press(h, KeyCode.ESCAPE, false, false);
        check(t + ": Esc deletes it and closes the microphone", !active(h) && file != null && !Files.exists(file) && MICS.getLast().closed && boxShown(h));

        var count = SENT.size();
        press(h, KeyCode.F3, true, false);
        file = file(h);
        press(h, KeyCode.ENTER, false, false);
        check(t + ": under a second is not sent: " + status(h), SENT.size() == count && !active(h) && !Files.exists(file) && status(h).contains("Too short"));

        failWith = "the connector is not running (test)";
        press(h, KeyCode.F3, true, false);
        Thread.sleep(1200);
        press(h, KeyCode.ENTER, false, false);
        until(() -> hint(h).contains("NOT sent"));
        file = file(h);
        check(t + ": a failed send keeps it on the pill: " + hint(h), active(h) && file != null && Files.exists(file));
        ThemePreview.save(writeArea(h), "03-not-sent-" + t);
        failWith = null;
        press(h, KeyCode.ENTER, false, false);
        until(() -> !active(h));
        check(t + ": Enter tries again and it goes; the file is gone", SENT.size() == count + 1 && !Files.exists(file));

        realSend(h);
        press(h, KeyCode.F3, true, false);
        Thread.sleep(1200);
        press(h, KeyCode.ENTER, false, false);
        until(() -> hint(h).contains("NOT sent"));
        file = file(h);
        check(t + ": the real send with no connector fails cleanly: " + hint(h), active(h) && Files.exists(file) && SENT.size() == count + 1);
        press(h, KeyCode.ESCAPE, false, false);
        check(t + ": and Esc deletes it", !active(h) && !Files.exists(file));
        fake(h);

        var paper = Files.writeString(Files.createTempFile("voice-preview", ".txt"), "a file waiting");
        attach(h, paper);
        check(t + ": files waiting: the send arrow", sendShown(h) && !micShown(h));
        press(h, KeyCode.F3, true, false);
        check(t + ": files waiting: no recording (" + status(h) + ")", !active(h) && status(h).contains("Files are waiting"));
        dropAttachment(h);
        Files.deleteIfExists(paper);

        press(h, KeyCode.F3, true, false);
        Thread.sleep(400);
        file = file(h);
        openChat(h, PreviewChats.MEERA);
        check(t + ": another chat deletes it: " + status(h), !active(h) && !Files.exists(file) && MICS.getLast().closed);

        ChatShots.open(h, PreviewChats.TRIP, 1180, 860);
        press(h, KeyCode.F3, true, false);
        Thread.sleep(400);
        file = file(h);
        ChatShots.close(h);
        Thread.sleep(300);
        check(t + ": closing the window deletes it and closes the microphone", !Files.exists(file) && MICS.getLast().closed);
    }

    static void until(Callable<Boolean> done) throws Exception {
        for (var i = 0; i < 80 && !done.call(); i++) Thread.sleep(100);
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
