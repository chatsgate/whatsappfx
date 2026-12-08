package chatsgate.whatsappfx.ui.link;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The pairing code must never be squeezed to an ellipsis by the wrapping text beside it. */
class CodeLabelTest {

    @Test
    void eightCharactersAreShownAsTwoGroupsOfFour() {
        assertEquals("ABCD-EFGH", LinkWindow.grouped("ABCDEFGH"));
        assertEquals("ABC", LinkWindow.grouped("ABC"));
    }

    @Test
    void theCodeKeepsItsFullWidthBesideWrappingText() throws Exception {
        var up = new CountDownLatch(1);
        try {
            Platform.startup(up::countDown);
        } catch (IllegalStateException already) {
            up.countDown();
        } catch (Throwable noScreen) {
            assumeTrue(false, "no JavaFX toolkit here: " + noScreen);
        }
        assertTrue(up.await(20, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
        var result = new CompletableFuture<double[]>();
        Platform.runLater(() -> {
            try {
                var said = new Label("On the phone: Settings, Linked devices, Link a device, Link with phone number instead, then type the code");
                said.setWrapText(true);
                var left = new VBox(said);
                var code = LinkWindow.codeLabel();
                code.setStyle("-fx-font-family: monospace; -fx-font-size: 42px; -fx-padding: 18 26 18 26;");
                code.setText(LinkWindow.grouped("ABCDEFGH"));
                var card = new HBox(60, left, new VBox(code));
                HBox.setHgrow(left, Priority.ALWAYS);
                new Scene(card, 500, 300);
                card.applyCss();
                card.layout();
                result.complete(new double[]{code.getWidth(), code.prefWidth(-1)});
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        var w = result.get(20, TimeUnit.SECONDS);
        assertTrue(w[1] > 100, "preferred width " + w[1]);
        assertTrue(w[0] >= w[1] - 0.5, "code laid out at " + w[0] + " of " + w[1] + " wanted");
    }
}
