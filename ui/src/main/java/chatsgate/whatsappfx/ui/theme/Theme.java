package chatsgate.whatsappfx.ui.theme;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.Palette;

import module java.base;

/**
 * Light or dark for every window and number (setting {@code theme}, light by default; Windows' own mode is not followed), and the
 * thickness of the chats window's coloured frame (setting {@code frameThickness}). A number's colour is the palette slot it holds:
 * slot i wears the sketch's i-th colour, so the stored colours need no change. Switching runs the listeners on the FX thread.
 */
public final class Theme {

    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Map<String, Map<String, String>> CACHE = new ConcurrentHashMap<>();
    private static volatile boolean dark;
    private static volatile int thickness = 8;
    private static Config config;

    private Theme() {}

    /** At start, from the settings. */
    public static void init(Config c) {
        config = c;
        dark = "dark".equals(c.theme());
        thickness = c.frameThickness();
    }

    public static boolean dark() { return dark; }

    public static int frameThickness() { return thickness; }

    /** For pictures and tests: a theme and a thickness without settings behind them. */
    public static void preview(boolean isDark, int frame) {
        thickness = frame;
        set(isDark);
    }

    /** FX thread. Saved at once, and every open window, card and menu takes it. */
    public static void set(boolean isDark) {
        if (dark == isDark) return;
        dark = isDark;
        if (config != null) config.theme(isDark ? "dark" : "light");
        for (var l : LISTENERS) l.run();
    }

    public static void toggle() { set(!dark); }

    public static String label() { return dark ? "Dark" : "Light"; }

    /** Runs after every switch of theme, on the FX thread. */
    public static void onChange(Runnable r) { LISTENERS.add(r); }

    /** Every role for the number wearing {@code colour}, in the current theme. */
    public static Map<String, String> roles(String colour) {
        return roles(colour, dark);
    }

    public static Map<String, String> roles(String colour, boolean isDark) {
        return CACHE.computeIfAbsent(isDark + colour, k -> {
            var i = slot(colour);
            return i >= 0 ? Roles.of(isDark, i) : Roles.of(isDark, colour, Oklch.hue(colour), Oklch.hue(colour) >= 200 && Oklch.hue(colour) <= 290);
        });
    }

    /** The looked-up colour names for a window's root. */
    public static String css(String colour) {
        return Css.style(roles(colour));
    }

    /** As {@link #css(String)} in a given theme: the photo viewer is dark in both. */
    public static String css(String colour, boolean isDark) {
        return Css.style(roles(colour, isDark));
    }

    /** What the number's colour looks like now: the sketch's colour of its palette slot (a colour of its own stays as it is). */
    public static String accent(String colour) {
        var i = slot(colour);
        return i >= 0 ? Roles.accent(i) : colour;
    }

    /** One role of the number's colour, e.g. "onAcc". */
    public static String role(String colour, String key) {
        return roles(colour).get(key);
    }

    static int slot(String colour) {
        return colour == null ? 0 : Palette.COLOURS.indexOf(colour.toLowerCase(Locale.ROOT));
    }
}
