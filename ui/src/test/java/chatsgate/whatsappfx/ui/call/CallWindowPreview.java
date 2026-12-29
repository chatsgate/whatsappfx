package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import javafx.application.Platform;

import module java.base;

import static chatsgate.whatsappfx.ui.call.Preview.*;
import static chatsgate.whatsappfx.ui.call.Script.*;

/**
 * Draws the call window in every state of the design (PRP 000W, sketch rounds 1 and 2) with made-up talk between Asha and Me,
 * checks what each shows, and saves a picture of each. Run it on the headless platform (JavaFX 26 jars,
 * {@code -Dglass.platform=Headless -Dprism.order=sw}) so nothing appears on the screen. Argument: the folder for the pictures.
 */
public final class CallWindowPreview {

    public static void main(String[] args) throws Exception {
        out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/call-preview"));
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        chatsgate.whatsappfx.ui.Keys.preview(args.length > 1 && args[1].equals("keys"));
        try {
            ringingAndConnecting();
            talking();
            lineLife();
            overlaps();
            longCall();
            muted();
            PreviewMoreShots.all();
            PreviewEndShots.all();
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void ringingAndConnecting() throws Exception {
        var c = call("ring", CallPhase.RINGING, 0, true, false, 460, 720);
        check("ringing: transcript layout from the start", c.w.layout.mode == LayoutMode.NORMAL);
        check("ringing: waits for the answer", c.w.header.transcribing.text.getText().equals("Transcribes when Asha answers"));
        check("ringing: F4 cancels", c.w.keys.labels.get("F4").equals("Cancel"));
        check("ringing: no red dot in the title", !c.w.stage.getTitle().startsWith("●"));
        shot(c, "01-ringing");
        c.session.phase(CallPhase.CONNECTING);
        settle(c);
        check("connecting: starting pill", c.w.header.transcribing.text.getText().startsWith("Starting transcription"));
        shot(c, "02-connecting");
        c.session.activeSince = System.currentTimeMillis() - 4000;
        c.session.phase(CallPhase.ACTIVE);
        fx(() -> { c.w.empty.them.level(0.5); c.w.empty.me.level(0.15); c.w.empty.draw(); return null; });
        settle(c);
        check("active, empty: listening", c.w.empty.kind == EmptyKind.LISTENING && c.w.header.status.getText().equals("0:04"));
        check("active: Transcribing in the title", c.w.stage.getTitle().startsWith("● Transcribing"));
        check("active: Deepgram + Groq pill, audio pill", c.w.header.transcribing.text.getText().equals("Transcribing · Deepgram + Groq") && c.w.header.audio.node.isVisible());
        shot(c, "03-active-nothing-said");
        close(c);
    }

    static void talking() throws Exception {
        var c = call("talk", CallPhase.ACTIVE, 39, true, false, 460, 720);
        c.feed.push(c1a());
        settle(c);
        var l8 = c.w.model.lines.get("L8");
        check("talking: your last line is refining", l8.refining(true, System.currentTimeMillis()));
        check("talking: Asha speaking now (partial)", c.w.model.lines.get("R9").partial());
        check("talking: one bracket for the first overlap", c.w.view.layout.blocks.stream().filter(b -> b instanceof Bracket).count() == 1);
        shot(c, "04-active-talking");
        advance(c, 2);
        c.feed.push(c1().subList(7, 10));
        settle(c);
        check("talking: the better text replaced the line, the changed word marked", c.w.model.lines.get("L8").shown().contains("blue bag") && !c.w.model.lines.get("L8").changed.isEmpty());
        check("talking: both speaking now, dashed bracket", c.w.view.layout.blocks.getLast() instanceof Bracket g && g.live());
        shot(c, "07-overlap-in-the-call");
        close(c);
    }

    static void lineLife() throws Exception {
        var c = call("life", CallPhase.ACTIVE, 36, true, false, 400, 300);
        c.feed.push(line("L8", 'm', 32, 35, "Great. And bring the blue back, the one with", "part"));
        shot(c, "05-line-1-speaking");
        c.feed.push(line("L8", 'm', 32, 36, "Great. And bring the blue back, the one with the wheels.", "wait"));
        shot(c, "05-line-2-refining");
        c.feed.push(line("L8", 'm', 32, 36, "Great. And bring the blue {back|bag}, the one with the wheels.", "enh"));
        shot(c, "05-line-3-enhanced");
        fx(() -> { c.w.model.lines.get("L8").changedUntil = 0; return null; });
        check("line life: settled with a star", c.w.view.of("L8").mark.getText().equals("✦"));
        shot(c, "05-line-4-settled");
        close(c);
    }

    static void overlaps() throws Exception {
        var c = call("ova", CallPhase.ACTIVE, 19.5, true, false, 460, 420);
        c.feed.push(List.of(line("R1", 'a', 12, 19.5, "Not yet. I was going to book the 8:40 train on Friday morning, but the later one gets in too", "part"),
                line("L2", 'm', 16, 19.5, "Wait, Friday doesn't work for me, I have the", "part")));
        settle(c);
        check("(a) live bracket with a cut-in tick", c.w.view.layout.blocks.getFirst() instanceof Bracket g && g.live() && c.w.view.layout.cuts.containsKey("R1"));
        shot(c, "07a-overlap-live");
        c.feed.push(List.of(line("R1", 'a', 12, 21, "Not yet. I was going to book the {eight forty|8:40} train on Friday morning, but the later one gets in too late for lunch.", "enh"),
                line("L2", 'm', 16, 20.5, "Wait, Friday doesn't work for me, I have the dentist at ten.", "same")));
        advance(c, 3);
        settle(c);
        check("(b) finished: solid bracket, tick stays", c.w.view.layout.blocks.getFirst() instanceof Bracket g && !g.live() && c.w.view.layout.cuts.containsKey("R1"));
        shot(c, "07b-overlap-finished");
        close(c);
        c = call("ovc", CallPhase.ACTIVE, 90, true, false, 460, 560);
        c.feed.push(List.of(line("R1", 'a', 80, 81.2, "Did you book it?", "same"), line("L2", 'm', 81.0, 82.4, "Not yet, I will, I mean", "same"),
                line("R3", 'a', 82.3, 83.2, "Do it tonight", "same"), line("L4", 'm', 83.3, 84.6, "Tonight, yes, okay", "same"),
                line("R5", 'a', 85.0, 85.8, "Good.", "same"), line("L6", 'm', 88, 90, "So, about the bags.", "same")));
        settle(c);
        check("(c) quick exchange: one bracket of 5 turns, then a line of its own", c.w.view.layout.blocks.getFirst() instanceof Bracket g && g.lines().size() == 5 && c.w.view.layout.blocks.get(1) instanceof One);
        shot(c, "07c-quick-exchange");
        close(c);
        c = call("ovd", CallPhase.ACTIVE, 24, true, false, 460, 360);
        c.feed.push(List.of(line("R1", 'a', 12, 21, "Not yet. I was going to book the 8:40 train on Friday morning, but the later one gets in too late for lunch.", "same"),
                line("L2", 'm', 17, 17.6, "yes", "same"), line("R3", 'a', 21.5, 23, "So Saturday then.", "same")));
        settle(c);
        check("(d) interjection is a chip, no bracket", c.w.view.layout.blocks.stream().anyMatch(b -> b instanceof Chip) && c.w.view.layout.blocks.stream().noneMatch(b -> b instanceof Bracket));
        shot(c, "07d-interjection-chip");
        close(c);
        c = call("ove", CallPhase.ACTIVE, 20, true, false, 460, 380);
        c.feed.push(List.of(line("R1", 'a', 12, 17, "Not yet. I was going to book the {eight forty|8:40} train on Friday.", "enh"),
                line("L2", 'm', 12.3, 17.2, "Not yet. I was going to book the eight forty train on Friday.", "same")));
        settle(c);
        check("(e) your microphone's copy of Asha is an echo", c.w.model.lines.get("L2").echo() && c.w.view.layout.blocks.stream().noneMatch(b -> b instanceof Bracket));
        shot(c, "07e-speakerphone-echo");
        close(c);
    }

    static void longCall() throws Exception {
        var c = call("long", CallPhase.ACTIVE, 581, true, false, 460, 720);
        c.feed.push(c2());
        settle(c);
        check("long call: follows the newest line", c.w.view.follow.following);
        fx(() -> { c.w.view.pane.setVvalue(0); return null; });
        settle(c);
        check("long call: scrolling up stops following", !c.w.view.follow.following);
        var top = fx(() -> c.w.view.follow.top());
        c.feed.push(c2more());
        settle(c);
        check("long call: 4 new lines counted, reader's place kept", c.w.view.follow.count.getText().equals("4 new lines") && c.w.view.follow.pill.isVisible() && fx(() -> c.w.view.follow.top()) == top);
        shot(c, "09-long-call-scrolled-up");
        fx(() -> { c.w.view.follow.jump(); return null; });
        settle(c);
        check("long call: End goes back down and follows", c.w.view.follow.following && !c.w.view.follow.pill.isVisible());
        shot(c, "09b-long-call-following");
        close(c);
    }

    static void muted() throws Exception {
        var c = call("mute", CallPhase.ACTIVE, 27, true, false, 460, 720);
        c.feed.push(c1().subList(0, 6));
        settle(c);
        c.session.mute(true);
        settle(c);
        c.feed.push(List.of(line("R7", 'a', 28.5, 32, "Yes, the {eight forty|8:40}. I'll book two seats and send you the booking.", "enh"), line("R11", 'a', 33, 36, "Hello? I think you are on mute.", "wait")));
        advance(c, 10);
        settle(c);
        check("muted: status, button and note", c.w.header.status.getText().endsWith("muted") && c.w.buttons.mute.caption.getText().equals("Unmute")
                && c.w.model.notes.stream().anyMatch(n -> n.text().startsWith("You muted at")));
        check("muted: F2 says Unmute", c.w.keys.labels.get("F2").equals("Unmute"));
        shot(c, "10-muted");
        close(c);
    }
}
