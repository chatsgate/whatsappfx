package chatsgate.whatsappfx.ui.theme;

import module java.base;

/**
 * The one scale of the app's look (PRP 002W), written here once: the text sizes, the corner radii by the size of the thing, the
 * spacing step and the two shadows. A stylesheet names them as {@code $t-body}, {@code $r-m} and so on and is read through
 * {@link #sheet}, which puts the values in; code that must style in Java takes the same values from {@link #of}. A size, a radius
 * or a shadow written as a bare number anywhere else is refused by ScaleTest, unless it is listed there with its reason.
 *
 * <p>Text: micro (key caps, times), small (hints, captions), label (second lines, menus of fields), body (what is read and
 * typed), title (names, row titles), head (a window's or a section's heading), display (the one big thing of a window).
 * Radii: s for small marks (key caps, ticks, code), m for controls (buttons, fields, bubbles, rows), l for containers (menus,
 * cards, dialogs, panels), full for what is round (search box, pills, discs). Space: multiples of 4.
 * Shade: a surface is flat; raise-1 lifts what lies on a surface and can be pressed (a floating button, a card), raise-2 what
 * floats over the window (a menu, a tooltip, a dialog, a toast). Pressed is one step darker, never a shadow inside.
 */
public final class Scale {

    private static final Map<String, String> TOKENS = new LinkedHashMap<>();
    private static final Map<String, String> SHEETS = new ConcurrentHashMap<>();
    private static final Pattern TOKEN = Pattern.compile("\\$([a-z][a-z0-9-]*)");

    static {
        var t = new String[][]{
                {"font", "\"Roboto\", \"Segoe UI\", sans-serif"}, {"mono", "\"Consolas\", \"Menlo\", monospace"},
                {"symbol", "\"Segoe UI Symbol\", \"Segoe UI\", \"Apple Symbols\", sans-serif"},
                {"t-micro", "11px"}, {"t-small", "12px"}, {"t-label", "13px"}, {"t-body", "14px"}, {"t-title", "16px"}, {"t-head", "20px"}, {"t-display", "28px"},
                {"r-s", "4"}, {"r-m", "8"}, {"r-l", "12"}, {"r-full", "999"},
                {"s-1", "4"}, {"s-2", "8"}, {"s-3", "12"}, {"s-4", "16"}, {"s-6", "24"},
                {"raise-1", "dropshadow(gaussian, rgba(0,0,0,0.20), 4, 0, 0, 1)"},
                {"raise-2", "dropshadow(gaussian, rgba(0,0,0,0.34), 16, 0, 0, 4)"}};
        for (var e : t) TOKENS.put(e[0], e[1]);
    }

    /** The text sizes as a piece of style for code that styles in Java: {@code BODY} is "-fx-font-size: 14px;". */
    public static final String MICRO = size("t-micro"), SMALL = size("t-small"), LABEL = size("t-label"), BODY = size("t-body"),
            TITLE = size("t-title"), HEAD = size("t-head"), DISPLAY = size("t-display");

    private Scale() {}

    private static String size(String name) { return "-fx-font-size: " + of(name) + ";"; }

    /** The value of one name of the scale, as a stylesheet would write it: {@code of("t-body")} is "14px". */
    public static String of(String name) {
        var v = TOKENS.get(name);
        if (v == null) throw new IllegalArgumentException("not in the scale: " + name);
        return v;
    }

    public static Set<String> names() { return TOKENS.keySet(); }

    /** The text with every {@code $name} replaced by its value; an unknown name is an error. */
    public static String apply(String css) {
        return TOKEN.matcher(css).replaceAll(m -> Matcher.quoteReplacement(of(m.group(1))));
    }

    /** A stylesheet of the app, by its resource path, as an address a scene takes: read once, the scale's values put in. */
    public static String sheet(String resource) {
        return SHEETS.computeIfAbsent(resource, r -> {
            try (var in = Scale.class.getResourceAsStream(r)) {
                if (in == null) throw new IllegalArgumentException("no stylesheet " + r);
                var css = apply(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                return "data:text/css;charset=utf-8;base64," + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** The shared sheet first (base.css: fonts, buttons, fields, menus, tooltips, scroll bars, focus), then the window's own, by path under ui/. */
    public static List<String> sheets(String... own) {
        var all = new ArrayList<String>();
        all.add(sheet("/chatsgate/whatsappfx/ui/base.css"));
        for (var o : own) all.add(sheet("/chatsgate/whatsappfx/ui/" + o));
        return all;
    }
}
