package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import javafx.scene.input.KeyCode;

import module java.base;

import static chatsgate.whatsappfx.ui.call.Preview.*;
import static chatsgate.whatsappfx.ui.call.Script.*;

/** The preview's states during the call beyond plain talking: off, toggled, the fallbacks, find, editing, the indicator, sizes, video. */
final class PreviewMoreShots {

    private PreviewMoreShots() {}

    static void all() throws Exception {
        off();
        toggled();
        fallbacks();
        find();
        edit();
        privacy();
        sizes();
        noMicrophone();
    }

    /** A microphone that would not open: the call goes on, and the status line and a note in the window say so. */
    static void noMicrophone() throws Exception {
        var c = call("nomic", CallPhase.ACTIVE, 12, false, false, 360, 540);
        c.session.sound("No microphone: the microphone did not open: tried 16 kHz mono, 16 kHz stereo, 48 kHz mono, 48 kHz stereo, 44.1 kHz mono, 44.1 kHz stereo (16-bit) on system default", true);
        settle(c);
        check("no microphone: the status line says so", c.w.header.status.getText().endsWith("no microphone"));
        check("no microphone: a note in the window", c.w.model.notes.stream().anyMatch(n -> n.text().startsWith("No microphone:")));
        shot(c, "19-no-microphone");
        c.session.otherDevice = "Speaker: Speakers (Realtek(R) Audio) (the system default would not open)";
        c.session.sound(c.session.soundNotice + "\n" + c.session.otherDevice, true);
        settle(c);
        check("another speaker than the default: said under the clock", c.w.header.status.getText().endsWith("\n" + c.session.otherDevice));
        shot(c, "19b-other-speaker");
        close(c);
        var e = call("speakers", CallPhase.ACTIVE, 12, false, false, 360, 540);
        e.session.echoHint = "Speakers may echo: use headphones";
        e.session.sound(null, false);
        settle(e);
        check("on speakers: the echo hint under the clock", e.w.header.status.getText().endsWith("\n" + e.session.echoHint));
        shot(e, "19c-speakers-echo-hint");
        close(e);
    }

    static void off() throws Exception {
        var c = call("off", CallPhase.ACTIVE, 185, false, false, 360, 600);
        check("never transcribed: the small classic window", c.w.layout.mode == LayoutMode.CLASSIC && c.w.header.transcribing.text.getText().startsWith("Not transcribing"));
        check("never transcribed: the Transcribe button", c.w.buttons.transcript.caption.getText().equals("Transcribe") && !c.w.buttons.transcript.on);
        shot(c, "11a-never-transcribed-classic");
        fx(() -> { c.w.keys.actions.get(KeyCode.F6).run(); return null; });
        settle(c);
        check("F6 in the small window: grows into the transcript layout", c.w.layout.mode != LayoutMode.CLASSIC && c.w.stage.getWidth() >= 400 && c.w.empty.kind == EmptyKind.LISTENING);
        shot(c, "11d-classic-then-transcribe");
        close(c);
    }

    static void toggled() throws Exception {
        var c = call("tog", CallPhase.ACTIVE, 205, true, false, 460, 640);
        c.feed.push(c1().subList(0, 3));
        settle(c);
        fx(() -> { c.w.keys.actions.get(KeyCode.F6).run(); return null; });
        check("F6 off: grey pill, no dot in the title, audio still recorded", c.w.header.transcribing.text.getText().startsWith("Not transcribing") && !c.w.stage.getTitle().startsWith("●") && c.w.header.audio.node.isVisible());
        advance(c, 340);
        fx(() -> { c.w.keys.actions.get(KeyCode.F6).run(); return null; });
        c.feed.push(line("R40", 'a', 546, 549, "Where were we? Oh yes, the photos.", "wait"));
        settle(c);
        check("F6 on again: notes for off and on", c.w.model.notes.size() == 2 && c.w.model.notes.get(1).text().startsWith("Transcription on again"));
        check("F6 on again: two transcribed stretches", c.w.track.spans.size() == 2);
        shot(c, "11b-transcription-off-and-on");
        fx(() -> { c.w.keys.actions.get(KeyCode.F6).run(); return null; });
        settle(c);
        shot(c, "11c-transcription-off");
        close(c);
    }

    static void fallbacks() throws Exception {
        var c = call("loc", CallPhase.ACTIVE, 400, true, false, 460, 720);
        c.feed.push(c2().subList(4, 7));
        settle(c);
        c.feed.engine = LiveEngine.LOCAL;
        c.feed.enhancing = false;
        c.feed.trouble = "deepgram nova-3: no answer for 3 s";
        c.feed.push(line("R50", 'a', 395, 398, "Okay, so what time then?", "loc"));
        settle(c);
        check("local engine: amber pill, banner, local tag", c.w.header.transcribing.text.getText().equals("Transcribing · on this PC") && c.w.banner.node.isVisible()
                && c.w.view.of("R50").mark.getText().equals("local"));
        check("local engine: a note marks the switch", c.w.model.notes.stream().anyMatch(n -> n.warn() && n.text().contains("switched to this PC")));
        shot(c, "12a-deepgram-failed-local-engine");
        close(c);
        c = call("groq", CallPhase.ACTIVE, 400, true, false, 460, 560);
        c.feed.push(c2().subList(4, 6));
        c.feed.engine = LiveEngine.GROQ_ALONE;
        c.feed.enhancing = false;
        c.feed.push(line("R50", 'a', 395, 398, "Okay, so what time then?", "groq"));
        settle(c);
        check("Groq alone: banner says no live words", c.w.banner.shown.contains("no live words"));
        shot(c, "12b-deepgram-failed-groq-alone");
        c.feed.engine = LiveEngine.STOPPED;
        settle(c);
        check("nothing left: stopped", c.w.header.transcribing.text.getText().equals("Transcription stopped"));
        shot(c, "12c-transcription-stopped");
        close(c);
    }

    static void find() throws Exception {
        var c = call("find", CallPhase.ACTIVE, 41, true, false, 460, 720);
        c.feed.push(c1().subList(0, 8));
        settle(c);
        fx(() -> { c.w.keys.actions.get(KeyCode.F3).run(); c.w.find.field.setText("train"); return null; });
        fx(() -> { c.w.find.step(1); return null; });
        check("find: 2 of 2 for train", c.w.find.count.getText().equals("2 of 2"));
        shot(c, "14-find");
        close(c);
    }

    static void edit() throws Exception {
        var c = call("edit", CallPhase.ACTIVE, 346, true, true, 460, 640);
        c.feed.push(c2().subList(5, 10));
        c.feed.push(line("R30", 'a', 346, 349, "Please do, Mum keeps asking", "part"));
        settle(c);
        fx(() -> { c.w.keys.actions.get(KeyCode.F7).run(); c.w.edit.move(-1); c.w.edit.move(-1); c.w.edit.move(-1); return null; });
        check("edit: Up/Down chose Asha's line", "R7".equals(c.w.ctx.selected));
        shot(c, "14b-1-edit-choose-line");
        fx(() -> { c.w.edit.open("R7", 7); return null; });
        check("edit: the word Kiran's is selected", "Kiran's".equals(fx(() -> c.w.edit.field.getSelectedText())));
        fx(() -> { c.w.edit.field.replaceSelection("Karan's"); return null; });
        shot(c, "14b-2-edit-line-open");
        fx(() -> { c.w.edit.save(); return null; });
        check("edit: corrected, machine text kept", c.w.model.lines.get("R7").shown().contains("Karan's") && c.w.model.lines.get("R7").machine().contains("Kiran's"));
        c.feed.push(line("R7", 'a', 327, 333, "Okay. Did you send the photos from {Karen's|Kirin's} wedding?", "enh"));
        settle(c);
        check("edit: a later better text does not overwrite the correction", c.w.model.lines.get("R7").shown().contains("Karan's"));
        check("edit: purple mark and undo toast", c.w.view.of("R7").mark.getText().contains("corrected by you") && c.w.toast.showing());
        shot(c, "14b-3-edit-saved");
        close(c);
    }

    static void privacy() throws Exception {
        var c = call("priv", CallPhase.ACTIVE, 22, true, false, 460, 720);
        c.feed.push(c1().subList(0, 5));
        settle(c);
        fx(() -> { c.w.keys.actions.get(KeyCode.F1).run(); return null; });
        check("privacy: F1 explains", c.w.pop.showing());
        shot(c, "16-privacy-explained");
        close(c);
    }

    static void sizes() throws Exception {
        var c = call("narrow", CallPhase.ACTIVE, 41, true, false, 340, 640);
        c.feed.push(c1());
        settle(c);
        check("narrow: slim layout, short pill, four keys", c.w.layout.mode == LayoutMode.NARROW && c.w.header.transcribing.text.getText().equals("Transcribing")
                && c.w.keys.bar.getChildren().size() == 4);
        shot(c, "17a-narrow-340");
        close(c);
        c = call("wide", CallPhase.ACTIVE, 41, true, false, 1000, 600);
        c.feed.push(c1());
        settle(c);
        check("wide: the column on the left", c.w.layout.mode == LayoutMode.WIDE);
        shot(c, "17b-wide-1000");
        close(c);
        var v = call("video", CallPhase.ACTIVE, 12, true, false, 460, 520, true);
        v.feed.push(c1().subList(0, 2));
        settle(v);
        check("video: the later note", v.w.model.notes.getFirst().text().startsWith("Video comes later"));
        shot(v, "18-video-later");
        close(v);
    }
}
