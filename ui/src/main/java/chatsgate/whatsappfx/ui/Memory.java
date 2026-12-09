package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.memory.FreeMemory;
import javafx.application.Platform;
import javafx.stage.Window;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** The app's side of {@link FreeMemory}: "Free memory now" and whether a person is looking at a window. */
final class Memory {

    private Memory() {}

    /** From the tray or Settings: off the FX thread, the result back on it. */
    static void free(Consumer<String> said) {
        Thread.ofVirtual().start(() -> {
            var line = FreeMemory.now("asked").summary();
            Platform.runLater(() -> said.accept(line));
        });
    }

    /** FX thread: a window a person can see (not one of the tray menu's parked, invisible stages). */
    static boolean anyShowing() {
        return Window.getWindows().stream().anyMatch(w -> w.isShowing() && w.getOpacity() > 0 && w.getX() > -30000);
    }

    /** Any thread. The tray menu's parked, invisible stages are not windows a person sees; a FX thread that does not answer counts as showing. */
    static boolean windowShowing() {
        var seen = new CompletableFuture<Boolean>();
        Platform.runLater(() -> seen.complete(anyShowing()));
        try {
            return seen.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            return true;
        }
    }
}
