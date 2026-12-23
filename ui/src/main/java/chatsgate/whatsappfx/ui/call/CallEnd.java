package chatsgate.whatsappfx.ui.call;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.util.Duration;

import module java.base;

/**
 * The end of the call. Without a transcript the window closes itself after a moment, as before. With one it stays: it waits for
 * the transcript file (the last better texts finish first), then shows where it is, and offers open, copy, edit and delete audio.
 * Delete audio asks for a second press, and removes only the sound.
 */
final class CallEnd {

    static final double SAVE_WAIT_S = 600, ARM_S = 5;

    final CallWindow w;
    final Timeline wait = new Timeline();
    final PauseTransition disarm = new PauseTransition(Duration.seconds(ARM_S));
    long at;
    boolean showing, armed, deleting, savedSeen;

    CallEnd(CallWindow w) {
        this.w = w;
        wait.getKeyFrames().add(new KeyFrame(Duration.millis(500), e -> poll()));
        wait.setCycleCount((int) (SAVE_WAIT_S * 2));
        disarm.setOnFinished(e -> { armed = false; show(); });
    }

    void ended() {
        at = System.currentTimeMillis();
        w.tick.stop();
        w.meters.stop();
        w.buttons.ended();
        w.session.removeTap(w.levels);
        if (w.model.lines.isEmpty()) {
            var close = new PauseTransition(Duration.seconds(CallWindow.CLOSE_AFTER_S));
            close.setOnFinished(e -> w.stage.close());
            close.play();
            return;
        }
        showing = true;
        w.edit.cancel();
        wait.play();
    }

    void poll() {
        var saved = w.feed == null ? null : w.feed.saved();
        if (saved != null && !savedSeen) {
            savedSeen = true;
            w.act.saveCorrections();
        }
        var audio = w.setup.audio;
        if (savedSeen && (w.closed || !audio.recording() || audio.file() != null || audio.deleted())) wait.stop();
        w.refresh();
    }

    /** The window closed: nothing is waited for any more, but for a transcript that corrections made in the window still have to go with. */
    void closed() {
        wait.stop();
        disarm.stop();
        if (w.feed != null && !savedSeen && !w.model.corrections().isEmpty()) wait.playFromStart();
    }

    /** The summary and the buttons, for how things stand now. */
    void show() {
        if (!showing) return;
        var feed = w.feed;
        var saved = feed == null ? null : feed.saved();
        var p = w.endedPanel;
        var when = w.track.hms(w.zero()) + " to " + w.track.hms(at);
        var file = saved == null ? null : (saved.getParent() == null ? "" : saved.getParent().getFileName() + java.io.File.separator) + saved.getFileName();
        var busy = TranscriptStats.refining(w.model, feed != null && feed.enhancing(), System.currentTimeMillis() - 1);
        var waiting = saved == null && wait.getStatus() == Animation.Status.RUNNING;
        var audio = w.setup.audio;
        var sound = !audio.recording() ? null : audio.deleted() ? "Audio deleted. The transcript stays." : audio.file() != null ? "Audio, both sides: " + audio.file() : "Audio: being saved…";
        p.show(when + (saved != null ? " · saved on this " + chatsgate.whatsappfx.wire.Os.DEVICE + ":" : waiting ? " · saving the transcript…" : " · the transcript was not saved"), file,
                TranscriptStats.of(w.model, w.view.layout, w.setup.who),
                waiting ? busy > 0 ? "Finishing: " + busy + (busy == 1 ? " line is" : " lines are") + " still being enhanced; the file is written when they are done." : "Writing the file…" : null,
                sound);
        var end = w.track.sec(at);
        p.strip(w.track.partial(end));
        var width = w.layout.mode == LayoutMode.WIDE ? 262 : Math.max(200, w.layout.root.getWidth() - 56);
        if (w.track.partial(end)) p.strip.show(0, end, w.track.spans(end), audio.recording(), w.track::hmsAt, width);
        var shown = new ArrayList<javafx.scene.layout.HBox>();
        shown.add(p.buttons.computeIfAbsent("F9", k -> p.button("F9", "Open the file", true, () -> CallFiles.open(w))));
        shown.add(p.buttons.computeIfAbsent("F11", k -> p.button("F11", "Open with…", false, () -> CallFiles.choose(w))));
        shown.add(p.buttons.computeIfAbsent("F8", k -> p.button("F8", "Copy all", false, w.act::copy)));
        if (w.setup.allowEdit) shown.add(p.buttons.computeIfAbsent("F7", k -> p.button("F7", "Edit", false, w.edit::toggle)));
        if (audio.file() != null && !audio.deleted()) shown.add(p.buttons.computeIfAbsent("F10", k -> p.button("F10", "Delete audio", false, this::deleteAudio)));
        shown.add(p.buttons.computeIfAbsent("F5", k -> p.button("F5", "Chat", false, w.setup.openChat)));
        shown.add(p.buttons.computeIfAbsent("Esc", k -> p.button("Esc", "Close", false, w.stage::close)));
        p.actions(shown);
        p.word("F7", w.edit.on ? "Done" : "Edit", null);
        p.word("F10", deleting ? "Deleting…" : armed ? "Press again to delete" : "Delete audio", armed ? "danger" : null);
        p.buttons.get("F9").setDisable(saved == null);
        p.buttons.get("F11").setDisable(saved == null);
    }

    void deleteAudio() {
        var audio = w.setup.audio;
        if (deleting || audio.file() == null) return;
        if (!armed) {
            armed = true;
            disarm.playFromStart();
            show();
            return;
        }
        armed = false;
        deleting = true;
        disarm.stop();
        show();
        Thread.ofVirtual().name("call-audio-delete").start(() -> {
            var done = audio.delete();
            Platform.runLater(() -> {
                deleting = false;
                w.toast.show(done ? "Audio deleted. The transcript stays." : "The audio could not be deleted (see the log).", null, null, 4);
                w.refresh();
            });
        });
    }
}
