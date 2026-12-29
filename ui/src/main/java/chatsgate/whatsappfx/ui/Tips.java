package chatsgate.whatsappfx.ui;

import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/**
 * The app's tooltip (PRP 002W): one look (base.css), one behaviour. It comes after half a second and wraps instead of running
 * across the screen. How long it stays is left as JavaFX has it: its timer is shared by all tooltips, and while a long one still
 * runs for a tooltip whose window has closed, no other tooltip appears. Where a control has a key, its tooltip is the place that always names it
 * ({@link Keys#tip}), whether the keys are shown on screen or not.
 */
public final class Tips {

    private Tips() {}

    public static Tooltip of(String words) {
        var t = new Tooltip(words);
        t.setShowDelay(Duration.millis(500));
        t.setWrapText(true);
        t.setMaxWidth(340);
        return t;
    }

    /** For a node that is not a control. */
    public static void on(Node node, String words) {
        Tooltip.install(node, of(words));
    }

    /** With the key that does the same. */
    public static void on(Node node, String words, String key) {
        on(node, Keys.tip(words, key));
    }
}
