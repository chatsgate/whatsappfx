package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.daemon.call.CallPhase;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

/**
 * The call window's keys, all single keys: F-keys for actions (a find or correction box may have the focus, so letters are not
 * used, except U to undo a correction while no box has it), Up and Down, Page Up and Page Down, End, Enter and Esc. Esc closes
 * what is open first (the explanation, find, editing), then minimises, or after the call closes the window.
 */
final class CallWindowKeys {

    private CallWindowKeys() {}

    static void bind(CallWindow w) {
        var s = w.session;
        w.keys.bind(KeyCode.F1, "All keys", w.act::pop)
                .bind(KeyCode.F2, "Mute", w.act::mute)
                .bind(KeyCode.F3, "Find", () -> { if (w.transcriptLayout) w.find.show(); })
                .bind(KeyCode.F4, "Hang up", () -> { if (s.phase().live()) s.hangup(); })
                .bind(KeyCode.F5, "Chat", w.setup.openChat)
                .bind(KeyCode.F6, "Transcript off", () -> { if (s.phase().live()) w.act.transcription(); else if (w.feed != null) CallFiles.reveal(w); })
                .bind(KeyCode.F7, "Edit", w.edit::toggle)
                .bind(KeyCode.F8, "Copy", () -> { if (w.transcriptLayout) w.act.copy(); })
                .bind(KeyCode.F9, "Open the file", () -> { if (EmptyState.noKey(w.empty.kind, w.feed == null ? null : w.feed.problem())) w.manageKeys(); else CallFiles.open(w); })
                .bind(KeyCode.F11, "Open with…", () -> { if (w.end.showing) CallFiles.choose(w); })
                .bind(KeyCode.F10, "Delete audio", () -> { if (w.end.showing) w.end.deleteAudio(); })
                .bind(KeyCode.F12, "Sound", () -> SoundMenu.show(w))
                .bind(KeyCode.END, "Latest", w.view.follow::jump)
                .bind(KeyCode.ESCAPE, "Minimise", () -> escape(w))
                .hint("Up/Down", "Choose line").hint("Enter", "Edit").hint("U", "Undo");
    }

    static void escape(CallWindow w) {
        if (w.pop.showing()) w.pop.hide();
        else if (w.find.open()) w.find.close();
        else if (w.edit.on) w.edit.leave();
        else if (!w.session.phase().live()) w.stage.close();
        else w.stage.setIconified(true);
        w.refresh();
    }

    /** The scene's key filter. A text box keeps every key but the F-keys. */
    static void key(CallWindow w, KeyEvent e) {
        var typing = w.stage.getScene().getFocusOwner() instanceof TextInputControl;
        if (typing && !e.getCode().isFunctionKey()) return;
        if (w.keys.handle(e)) return;
        if (e.isControlDown() || e.isAltDown() || e.isShiftDown() || e.isMetaDown()) return;
        var page = w.view.pane.getViewportBounds().getHeight() * 0.9;
        switch (e.getCode()) {
            case UP -> { if (w.edit.on) w.edit.move(-1); else w.view.follow.by(-48); }
            case DOWN -> { if (w.edit.on) w.edit.move(1); else w.view.follow.by(48); }
            case PAGE_UP -> w.view.follow.by(-page);
            case PAGE_DOWN -> w.view.follow.by(page);
            case ENTER -> { if (w.edit.on && w.ctx.selected != null) w.edit.open(w.ctx.selected, -1); else return; }
            case U -> {
                var id = w.model.undo();
                if (id == null) return;
                w.draw();
                w.act.saveCorrections();
                w.toast.show("Correction taken back", null, null, 3);
            }
            default -> { return; }
        }
        e.consume();
    }

    /** The bottom row for the state the call is in, with the words that change (Mute or Unmute, Hang up or Cancel ...). */
    static void row(CallWindow w, CallPhase phase, boolean on) {
        var k = w.keys;
        var ringing = phase == CallPhase.CALLING || phase == CallPhase.RINGING;
        k.label(KeyCode.F2, w.session.muted() ? "Unmute" : "Mute");
        k.label(KeyCode.F4, ringing ? "Cancel" : "Hang up");
        k.label(KeyCode.F6, phase == CallPhase.ENDED ? "Show in folder" : w.layout.mode == LayoutMode.NARROW ? on ? "Off" : "On"
                : !w.transcriptLayout ? "Transcribe" : on ? "Transcript off" : "Transcript on");
        k.label(KeyCode.F7, w.edit.on ? "Done" : "Edit");
        k.label(KeyCode.ESCAPE, w.edit.on ? "Leave" : phase == CallPhase.ENDED ? "Close" : "Minimise");
        k.label(KeyCode.F1, w.layout.mode == LayoutMode.NARROW ? "All keys" : "About this");
        k.show(WindowState.keys(w.layout.mode, phase, on, w.edit.on, w.setup.allowEdit, w.feed != null));
    }

    /** The wide window's strip above the transcript: Find and Copy always in view. */
    static Node tools(CallWindow w) {
        var find = tool("search", "F3", "Find", () -> w.find.show());
        var copy = tool("copy", "F8", "Copy", w.act::copy);
        var bar = new HBox(10, find, copy);
        bar.getStyleClass().addAll("tool", "tool-wide");
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    static Node tool(String icon, String key, String word, Runnable r) {
        var b = new HBox(6, CallIcons.of(icon, 14, Color.web("#d1d7db"), "ink-2"), Keys.cap(key), new Label(word));
        Tips.on(b, word, key);
        b.getStyleClass().add("tbtn");
        b.setAlignment(Pos.CENTER);
        b.setOnMouseClicked(e -> r.run());
        return b;
    }
}
