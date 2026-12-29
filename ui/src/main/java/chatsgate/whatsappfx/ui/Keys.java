package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import module java.base;

/**
 * Whether the keys are named on screen (PRP 002W): the setting "Show the F-keys" of Settings, General, for every window, dialog,
 * card and button of the app, not only for the line under the chats. Hidden means hidden: no key cap, no key in a button's text,
 * no row of keys. The keys themselves work either way, and a tooltip may always name its key ({@link #tip}), so no key is lost.
 * A window that shows keys asks here when it is built and is told when the setting changes, until it closes ({@link #watch}).
 */
public final class Keys {

    private static final List<Runnable> WATCHERS = new CopyOnWriteArrayList<>();
    private static final String STRIPPED = "whatsappfx.key-text";
    private static final Pattern LEADING = Pattern.compile("((?:Shift\\+|Ctrl\\+|Alt\\+)?F\\d{1,2}) +(\\S.*)");
    private static final Pattern MARK = Pattern.compile("\\{([^{}|]*)\\|([^{}|]*)\\}");
    private static volatile Config config;
    private static volatile Boolean preview;

    private Keys() {}

    /** At start, from the settings. */
    public static void init(Config c) { config = c; }

    /** For pictures and tests: shown or hidden without settings behind it. */
    public static void preview(boolean shown) {
        preview = shown;
        changed();
    }

    public static boolean shown() {
        var p = preview;
        if (p != null) return p;
        var c = config;
        return c != null && c.showKeys();
    }

    /** FX thread. The setting was switched: every open window that shows keys draws them again. */
    public static void changed() {
        for (var w : WATCHERS) w.run();
    }

    /** {@code redraw} runs on every switch of the setting until {@code window} is hidden. FX thread. */
    public static void watch(Window window, Runnable redraw) {
        WATCHERS.add(redraw);
        window.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> WATCHERS.remove(redraw));
    }

    /** A button's or a link's words: with the key after them while keys are shown, the words alone otherwise. */
    public static String label(String words, String key) {
        return shown() ? words + "   " + key : words;
    }

    /** A sentence that names a key, or the one that does without it. */
    public static String say(String withKey, String without) {
        return shown() ? withKey : without;
    }

    /**
     * A longer text with its key-naming parts marked as <code>{with the key|without it}</code>: each takes the first form while keys
     * are shown and the second otherwise. Text without such marks comes back as it is.
     */
    public static String text(String marked) {
        if (marked == null || marked.indexOf('{') < 0) return marked;
        return MARK.matcher(marked).replaceAll(m -> Matcher.quoteReplacement(m.group(shown() ? 1 : 2)));
    }

    /** A tooltip's words: always with the key, so a hidden key can still be found. */
    public static String tip(String words, String key) {
        return words + " (" + key + ")";
    }

    /** The small cap that names a key beside a word; it takes no room while keys are hidden. */
    public static Label cap(String key) {
        var l = new Label(key);
        l.getStyleClass().add("key-cap");
        l.setMinWidth(Region.USE_PREF_SIZE);
        show(l);
        return l;
    }

    /** Everything under {@code root} that exists only to name keys (style classes key-cap, key-line, key-hint) is shown or hidden by the setting. */
    public static void sweep(javafx.scene.Parent root) {
        for (var c : new String[]{".key-cap", ".key-line", ".key-hint"})
            for (var n : root.lookupAll(c)) if (!(n instanceof Label l) || !l.getText().isEmpty()) show(n);
    }

    /**
     * For buttons that come from a library with the key written before the word ("F3 Dictate"): under {@code root} each shows the
     * word alone while keys are hidden, and its tooltip names the key. A text the library sets later is treated the same.
     */
    public static void strip(javafx.scene.Parent root) {
        for (var n : root.lookupAll(".button")) if (n instanceof javafx.scene.control.ButtonBase b) {
            if (b.getProperties().putIfAbsent(STRIPPED, "") == null) b.textProperty().addListener((o, was, now) -> strip(b));
            strip(b);
        }
    }

    private static void strip(javafx.scene.control.ButtonBase b) {
        var text = b.getText();
        if (text == null) return;
        var m = LEADING.matcher(text);
        if (m.matches()) {
            b.getProperties().put(STRIPPED, text);
            if (b.getTooltip() == null) b.setTooltip(Tips.of(tip(m.group(2), m.group(1))));
            if (!shown()) b.setText(m.group(2));
        } else if (shown() && b.getProperties().get(STRIPPED) instanceof String full && full.endsWith(text) && !full.equals(text)) b.setText(full);
    }

    /** Shows or hides a node that exists only to name keys (a cap, a row of them), by the setting. */
    public static void show(Node n) {
        n.setVisible(shown());
        n.setManaged(shown());
    }
}
