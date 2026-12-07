package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.core.Log;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import module java.base;

/** The small jobs of the call window's buttons: the transcript as plain text to the clipboard, the file opened or shown in its folder. */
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

    static void open(Path file) {
        if (file == null) return;
        Thread.ofVirtual().name("open-transcript").start(() -> {
            try {
                java.awt.Desktop.getDesktop().open(file.toFile());
            } catch (Exception e) {
                Log.warn("could not open the transcript: " + e.getMessage());
            }
        });
    }

    static void reveal(Path file) {
        if (file == null) return;
        Thread.ofVirtual().name("show-transcript").start(() -> {
            try {
                var os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
                if (os.contains("win")) new ProcessBuilder("explorer.exe", "/select," + file.toAbsolutePath()).start();
                else if (os.contains("mac")) new ProcessBuilder("open", "-R", file.toAbsolutePath().toString()).start();
                else java.awt.Desktop.getDesktop().open(file.getParent().toFile());
            } catch (Exception e) {
                Log.warn("could not show the transcript in its folder: " + e.getMessage());
            }
        });
    }
}
