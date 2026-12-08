package chatsgate.whatsappfx.ui;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A click on a Settings row acts once; a click on its switch must not also reach the row and undo it. */
class SettingsRowClickTest {

    @Test
    void rowAndSwitchEachActOnce() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException already) {
            // started by another test
        } catch (Throwable noScreen) {
            assumeTrue(false, "no JavaFX toolkit here: " + noScreen);
        }
        Platform.setImplicitExit(false);
        var done = new CompletableFuture<int[]>();
        Platform.runLater(() -> {
            try {
                var row = new AtomicInteger();
                var flip = new AtomicInteger();
                var toggle = SettingsWindow.toggle(false, flip::incrementAndGet);
                var node = SettingsWindow.clickable(SettingsWindow.row("Title", "line", toggle, false), row::incrementAndGet);
                click(toggle);
                click(node);
                done.complete(new int[]{row.get(), flip.get()});
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        assertArrayEquals(new int[]{1, 1}, done.get(20, TimeUnit.SECONDS));
    }

    static void click(javafx.scene.Node n) {
        Event.fireEvent(n, new MouseEvent(MouseEvent.MOUSE_CLICKED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false, false, false, false, false, false, true, null));
    }
}
