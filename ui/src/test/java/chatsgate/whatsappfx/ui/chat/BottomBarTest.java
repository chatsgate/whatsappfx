package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Config;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The line along the bottom: hidden for everyone until chosen, and what it said about an action is still said while it is hidden. */
class BottomBarTest {

    @Test
    void settingsWrittenBeforeItExistedKeepItHidden() throws Exception {
        var old = new TomlMapper().readValue("theme = 'light'\nframeThickness = 8\n", Config.class);
        assertFalse(old.showKeys());
        assertFalse(old.showMemory());
    }

    @Test
    void hiddenShownAndTheNote() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException already) {
            // started by another test
        } catch (Throwable noScreen) {
            assumeTrue(false, "no JavaFX toolkit here: " + noScreen);
        }
        Platform.setImplicitExit(false);
        var done = new CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                var status = new Label();
                var b = new BottomBar(new Legend().bar, status);
                assertFalse(b.foot.isManaged());
                status.setText("12 chats");
                assertEquals("", b.note.getText());
                status.setText("NOT sent (offline)");
                assertEquals("NOT sent (offline)", b.note.getText());
                b.show(false, true);
                assertTrue(b.foot.isManaged() && b.memory.isManaged() && !b.keys.isManaged());
                assertEquals("", b.note.getText());
                status.setText("sent");
                assertEquals("", b.note.getText(), "the line itself says it");
                b.close();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }
}
