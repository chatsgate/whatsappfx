package chatsgate.whatsappfx.ui.call;

import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import module java.base;

/** The small jobs of the call window's buttons: the transcript as plain text to the clipboard. */
final class CallChores {

    private CallChores() {}

    /** Every finished line as "[18:42:09] Asha: ...", in the order spoken; FX thread. Returns how many lines. */
    static int copy(TranscriptModel m, StreamContext ctx) {
        var lines = m.ordered().stream().filter(l -> !l.partial() && !l.shown().isBlank()).toList();
        var text = lines.stream().map(l -> "[" + ctx.hms(l.start()) + "] " + l.speaker() + (l.echo() ? " (echo)" : "") + ": " + l.shown()).collect(Collectors.joining("\n", "", "\n"));
        var c = new ClipboardContent();
        c.putString(text);
        Clipboard.getSystemClipboard().setContent(c);
        return lines.size();
    }
}
