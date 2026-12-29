package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.memory.FreeMemory;
import chatsgate.whatsappfx.daemon.memory.Reading;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * What the app uses now, as a rounded chip with a coloured dot: the memory in RAM, and beside it what the app has claimed, because a trim
 * moves memory out of RAM without giving it back. Read every three seconds, only while shown; a click frees memory.
 */
final class MemoryChip extends Label {

    static final long PERIOD_MS = 3_000;

    private final Circle dot = new Circle(4);
    private final Tooltip tip = Tips.of("");
    private volatile Thread reader;
    private volatile boolean freeing;

    MemoryChip() {
        getStyleClass().add("memory-chip");
        setGraphic(dot);
        setMinWidth(Region.USE_PREF_SIZE);
        setTooltip(tip);
        setText("Memory …");
        setOnMouseClicked(e -> free());
    }

    void run(boolean on) {
        var old = reader;
        if (on == (old != null)) return;
        reader = null;
        if (old != null) old.interrupt();
        if (on) reader = Thread.ofVirtual().name("memory-chip").start(this::read);
    }

    private void read() {
        while (Thread.currentThread() == reader) {
            try {
                var now = Reading.now();
                var ram = now.workingSet() >= 0 ? now.workingSet() : Reading.residentElsewhere();
                Platform.runLater(() -> show(now, ram));
                Thread.sleep(PERIOD_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    void show(Reading r, long ram) {
        if (freeing) return;
        setText(text(r, ram));
        var colour = colour(Math.max(r.privateBytes(), ram));
        dot.setFill(Color.web(colour));
        setStyle("-fx-background-color: " + colour + "29;");
        tip.setText((r.privateBytes() < 0 ? "" : "In RAM: what the app holds in memory now. Claimed: everything it has asked for, also what was moved out of RAM.\n")
                + "Messages and windows: " + r.heapUsed() + " MB of " + r.heapCommitted() + " MB. Click to free memory now.");
    }

    static String text(Reading r, long ram) {
        if (ram < 0) return r.heapCommitted() + " MB";
        return ram + " MB in RAM" + (r.privateBytes() < 0 ? "" : "  ·  " + r.privateBytes() + " MB claimed");
    }

    /** Blue as after a start, then yellow, orange and red as it grows towards the point where the app is in trouble. */
    static String colour(long mb) {
        return mb >= 900 ? "#e5534b" : mb >= 700 ? "#e8873a" : mb >= 500 ? "#d4aa3a" : "#4c8dff";
    }

    private void free() {
        if (freeing) return;
        freeing = true;
        setText("Freeing memory…");
        Thread.ofVirtual().start(() -> {
            try {
                FreeMemory.now("asked");
            } catch (RuntimeException e) {
                Log.warn("memory not freed: " + e.getMessage());
            } finally {
                freeing = false;
            }
        });
    }
}
