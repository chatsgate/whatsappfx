package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.transcribe.TranscriptLine;
import javafx.scene.input.KeyCode;

import module java.base;

import static chatsgate.whatsappfx.ui.call.Preview.*;
import static chatsgate.whatsappfx.ui.call.Script.*;

/** The preview's ended screens: saving, saved, corrected after the call, a call transcribed only in part, and Delete audio. */
final class PreviewEndShots {

    private PreviewEndShots() {}

    static void all() throws Exception {
        ended();
        endedToggled();
        endedWide();
    }

    /** A transcript file as the pipeline writes it, in the preview's folder. */
    static Path file(String name, List<TranscriptLine> lines) throws Exception {
        var dir = Files.createDirectories(out.resolve("transcripts"));
        var md = dir.resolve(name);
        var rows = new ArrayList<>(List.of("# Call with Asha", ""));
        for (var l : lines) {
            rows.add(Corrections.head(l.speaker(), l.start()) + "00:00.0 · enhanced: " + l.text());
            rows.add("> live (deepgram nova-3): " + l.original());
            rows.add("");
        }
        Files.write(md, rows);
        return md;
    }

    static void ended() throws Exception {
        var c = call("end", CallPhase.ACTIVE, 2, true, true, 460, 720);
        advance(c, 870);
        c.feed.push(c3());
        settle(c);
        fx(() -> { c.session.hangup(); return null; });
        settle(c);
        check("ended: the window stays, buttons give way to actions", c.w.stage.isShowing() && c.w.end.showing && c.w.layout.root.getChildren().contains(c.w.endedPanel.actions));
        check("ended: saving while the last line is enhanced", c.w.header.transcribing.text.getText().startsWith("Saving") && c.w.endedPanel.finishing.isVisible());
        check("ended: status", c.w.header.status.getText().startsWith("Call ended  ·  14:32"));
        shot(c, "15a-ended-saving");
        var lines = new ArrayList<>(c3());
        lines.set(4, line("R85", 'a', 861.5, 863, "Bye, take care.", "same"));
        c.feed.push(lines.get(4));
        c.feed.saved = file("2026-12-06-Asha.md", lines);
        Thread.sleep(700);
        settle(c);
        check("ended: saved, path and count shown", c.w.header.transcribing.text.getText().equals("Transcript saved") && c.w.endedPanel.path.getText().endsWith("2026-12-06-Asha.md")
                && c.w.endedPanel.stats.getText().contains("words"));
        check("ended: transcribed the whole call, so no strip", !c.w.endedPanel.strip.node.isVisible());
        shot(c, "15b-ended-saved");
        fx(() -> { c.w.keys.actions.get(KeyCode.F7).run(); c.w.edit.open("R83", 6); c.w.edit.field.replaceSelection("red"); c.w.edit.save(); return null; });
        Thread.sleep(400);
        var md = Files.readString(c.feed.saved);
        check("ended, edit: the file has the correction and what was heard", md.contains("corrected by you: Will do. And don't forget the red bag!") && md.contains("> heard: Will do. And don't forget the blue bag!")
                && Files.exists(c.feed.saved.resolveSibling("2026-12-06-Asha.corrections.json")));
        fx(() -> { c.w.edit.move(1); return null; });
        shot(c, "15c-ended-edit");
        close(c);
    }

    static void endedToggled() throws Exception {
        var c = call("endt", CallPhase.ACTIVE, 2, true, false, 460, 720);
        advance(c, 198);
        c.feed.push(c1().subList(0, 4));
        settle(c);
        fx(() -> { c.w.keys.actions.get(KeyCode.F6).run(); return null; });
        advance(c, 340);
        fx(() -> { c.w.keys.actions.get(KeyCode.F6).run(); return null; });
        c.feed.push(line("R40", 'a', 541, 544, "Where were we? Oh yes, the photos.", "same"));
        advance(c, 330);
        settle(c);
        c.feed.saved = file("2026-12-06-Asha-2.md", c1().subList(0, 4));
        fx(() -> { c.session.hangup(); return null; });
        Thread.sleep(700);
        settle(c);
        check("ended, toggled: the strip shows on, off, on", c.w.endedPanel.strip.node.isVisible() && c.w.track.spans(c.w.track.sec(c.w.end.at)).size() == 2);
        fx(() -> { c.w.keys.actions.get(KeyCode.F10).run(); return null; });
        settle(c);
        check("delete audio: first press only asks", c.audio.deletes == 0 && c.w.end.armed);
        shot(c, "15d-ended-strip-delete-asks");
        fx(() -> { c.w.keys.actions.get(KeyCode.F10).run(); return null; });
        Thread.sleep(400);
        settle(c);
        check("delete audio: second press deletes, the transcript stays", c.audio.deletes == 1 && c.w.endedPanel.sound.getText().startsWith("Audio deleted")
                && !c.w.endedPanel.actions.getChildren().contains(c.w.endedPanel.buttons.get("F10")) && Files.exists(c.feed.saved));
        shot(c, "15e-ended-audio-deleted");
        close(c);
    }

    static void endedWide() throws Exception {
        var c = call("endw", CallPhase.ACTIVE, 2, true, true, 1000, 680);
        advance(c, 870);
        var lines = new ArrayList<>(c3());
        lines.set(4, line("R85", 'a', 861.5, 863, "Bye, take care.", "same"));
        c.feed.push(lines);
        c.feed.saved = file("2026-12-06-Asha-3.md", lines);
        fx(() -> { c.session.hangup(); return null; });
        Thread.sleep(700);
        settle(c);
        check("ended, wide: summary in the left column", c.w.layout.mode == LayoutMode.WIDE && c.w.layout.column.getChildren().contains(c.w.endedPanel.summary));
        shot(c, "17c-wide-ended");
        close(c);
    }
}
