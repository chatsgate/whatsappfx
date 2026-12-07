package chatsgate.whatsappfx.ui.call;

import module java.base;

/** What the call window's buttons and keys do: mute, the transcript switch, the explanation, copy, and saving corrections. */
final class CallActions {

    /** The transcript window's size for the rest of the run, as the person last set it. */
    static final double[] SIZE = {CallWindow.W, CallWindow.H};

    final CallWindow w;

    CallActions(CallWindow w) { this.w = w; }

    void mute() { if (w.session.phase().live()) w.session.mute(!w.session.muted()); }

    /** F6: this call only, either way. Whatever was transcribed stays and is saved at the end; a note marks each switch. */
    void transcription() {
        var feed = w.feed;
        if (feed == null || !w.session.phase().live()) return;
        feed.toggle();
        if (feed.problem() != null && !feed.on()) w.toast.show(feed.problem(), null, null, 6);
        w.track.switched(feed.on());
        w.refresh();
        w.draw();
    }

    /** The privacy indicator's explanation, with every key (F1 or a click on the pill). */
    void pop() {
        if (w.pop.showing()) {
            w.pop.hide();
            return;
        }
        var feed = w.feed;
        var on = feed != null && feed.on() && w.session.phase().live();
        var saved = feed == null ? null : feed.saved();
        w.pop.show(w.setup.who, on, on ? feed.engine() : LiveEngine.CLOUD, w.setup.audio.recording(), saved == null ? null : saved.toString(),
                WindowState.all(w.setup.allowEdit), Math.min(350, w.layout.root.getWidth() - 20));
    }

    void copy() {
        var n = CallChores.copy(w.model, w.ctx);
        w.toast.show("Copied " + n + (n == 1 ? " line" : " lines"), null, null, 2.2);
    }

    /** A line was corrected: saved beside the transcript once there is one, and U takes it back. */
    void corrected() {
        w.toast.show("Line corrected", "U", "Undo", 6);
        saveCorrections();
    }

    void saveCorrections() {
        var file = w.feed == null ? null : w.feed.saved();
        if (file == null) return;
        var machine = new LinkedHashMap<String, String>();
        var heads = new LinkedHashMap<String, String>();
        for (var l : w.model.lines.values()) {
            machine.put(l.id(), l.machine());
            heads.put(l.id(), Corrections.head(l.line.speaker(), l.start()));
        }
        w.corrections.save(file, w.model.corrections(), machine, heads);
    }

    /** Remembers the size of a transcript window, so the next call opens the same. */
    void remember() {
        if (!w.transcriptLayout || !w.stage.isShowing() || w.stage.isIconified() || w.stage.isMaximized()) return;
        SIZE[0] = w.stage.getWidth();
        SIZE[1] = w.stage.getHeight();
    }
}
