package chatsgate.whatsappfx.ui;

import javafx.scene.Parent;
import javafx.scene.image.Image;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import littlejlib.vertbar.VertBar;
import chatsgate.whatsappfx.daemon.Palette;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import leasegate.frame.TaskbarTheme;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.DarkFrame;
import chatsgate.whatsappfx.ui.theme.Theme;

import module java.base;

/**
 * What tells one number's windows from another's, and what makes every window light or dark: the colours of the theme for the
 * number's colour ({@link Theme}) on the window's root, its name in the title, the taskbar icon repainted in its colour. Every
 * window and dialog has the app's own bar (vertbar) on the number's wash ({@link #bar}); one still left with the system title bar
 * has it painted in the theme by DWM, with the number's colour as its edge. A window is dressed once when it is made ({@link #dress}) and again whenever the person
 * changes the name, the colour or the theme, while it is open.
 */
public final class Look {

    private static final Map<Hub, List<Dressed>> OPEN = new ConcurrentHashMap<>();
    private static final Map<String, List<Image>> ICONS = new ConcurrentHashMap<>();
    private static final String BAR = "whatsappfx.bar";

    static { Theme.onChange(Look::restyleAll); }

    private record Dressed(Stage stage, Parent root, Supplier<String> title, boolean themed, Runnable after) {}

    private Look() {}

    /** The window's title, its colours and its icon now, and again on every change of the number's name or colour, until it is hidden. FX thread. */
    public static void dress(Hub hub, Stage stage, Parent root, Supplier<String> title, boolean themed) {
        dress(hub, stage, root, title, themed, () -> {});
    }

    /** As above; {@code after} runs on every re-dressing too, for what the window itself shows of the name. {@code themed} false: a window of its own light look (the link window). */
    public static void dress(Hub hub, Stage stage, Parent root, Supplier<String> title, boolean themed, Runnable after) {
        var d = new Dressed(stage, root, title, themed, after);
        OPEN.computeIfAbsent(hub, h -> new CopyOnWriteArrayList<>()).add(d);
        paint(hub, d);
        Popups.closeWith(stage);
        stage.setOnShown(e -> frame(hub, d));
        stage.showingProperty().addListener((o, was, now) -> { if (!now) OPEN.getOrDefault(hub, new CopyOnWriteArrayList<>()).remove(d); });
    }

    /** The name or the colour of this number changed: every open window of it is dressed again. FX thread. */
    public static void restyle(Hub hub) {
        for (var d : OPEN.getOrDefault(hub, List.of())) { paint(hub, d); frame(hub, d); }
    }

    /** Every window of every number, after a number was added or removed, or the theme switched. */
    public static void restyleAll() {
        for (var h : OPEN.keySet()) restyle(h);
    }

    /**
     * The app's own bar over {@code content}, as the window's root: the icon and the title at the left, close at the right (a
     * dialog has no minimise and maximise). Before the stage is shown; {@link #dress} then keeps the bar's title and icon. FX thread.
     */
    public static VBox bar(Stage stage, Region content, boolean dialog) {
        stage.initStyle(StageStyle.EXTENDED);
        var bar = new VertBar(stage);
        bar.getStyleClass().add("win-bar");
        if (dialog) for (var id : new String[]{"#vertbar-minimise", "#vertbar-maximise"}) {
            var b = bar.lookup(id);
            if (b != null && b.getParent() instanceof javafx.scene.layout.Pane p) p.getChildren().remove(b);
        }
        stage.titleProperty().subscribe(bar::title);
        VBox.setVgrow(content, Priority.ALWAYS);
        var root = new VBox(bar, content);
        root.getStyleClass().add("win-root");
        stage.getProperties().put(BAR, bar);
        return root;
    }

    /** The number whose window {@code w} is, or belongs to (a dialog over it, a menu of it); null when it is nobody's. */
    public static Hub hub(Window w) {
        for (var x = w; x != null; x = Popups.owner(x))
            for (var e : OPEN.entrySet()) for (var d : e.getValue()) if (d.stage() == x) return e.getKey();
        return null;
    }

    /** The colour a window over {@code owner} wears: its number's, or the first of the palette when it is nobody's. */
    public static String colour(Window owner) {
        var h = hub(owner);
        return h != null ? h.colour() : Palette.COLOURS.getFirst();
    }

    /** The small picture of a number for a bar: the app's mark in its colour. */
    public static Image mark(Hub hub) {
        return AccountBrand.of(hub).icons().header(28);
    }

    private static void paint(Hub hub, Dressed d) {
        d.stage().setTitle(d.title().get());
        if (d.stage().getProperties().get(BAR) instanceof VertBar bar) bar.icon(mark(hub));
        d.root().setStyle(style(hub));
        d.stage().getIcons().setAll(icons(hub));
        d.after().run();
    }

    private static void frame(Hub hub, Dressed d) {
        if (!d.stage().isShowing() || d.stage().getStyle() == StageStyle.EXTENDED) return;
        titleBar(d.stage(), hub.colour(), d.themed() && Theme.dark());
    }

    /** A dialog's system title bar in the theme: the header's colour, its text, and the number's colour as the edge. */
    public static void titleBar(Stage stage, String colour, boolean dark) {
        var r = Theme.roles(colour, dark);
        DarkFrame.paint(stage, rgb(Color.web(r.get("head"))), rgb(Color.web(r.get("text"))), rgb(Color.web(r.get("acc"))), dark);
    }

    /** The colour names of the stylesheets, set on a window's root: every role of the theme for this number. */
    public static String style(Hub hub) {
        return Theme.css(hub.colour());
    }

    /** The taskbar icon in the number's colour (the shipped icon for the first palette colour). */
    public static List<Image> icons(Hub hub) {
        return ICONS.computeIfAbsent(hub.colour() + TaskbarTheme.isDark(), k -> AccountBrand.of(hub).icons().window(TaskbarTheme.isDark()));
    }

    public static Color mix(Color a, Color b, double t) { return a.interpolate(b, t); }

    /** Black or white text, whichever reads better on this colour. */
    public static Color textOn(Color c) {
        var l = 0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue();
        return l > 0.55 ? Color.web("#0b1a12") : Color.web("#fafafa");
    }

    public static String hex(Color c) {
        return String.format("#%02x%02x%02x", Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255), Math.round(c.getBlue() * 255));
    }

    static int rgb(Color c) {
        return (int) (Math.round(c.getRed() * 255) << 16 | Math.round(c.getGreen() * 255) << 8 | Math.round(c.getBlue() * 255));
    }

    /** A small round swatch of the number's colour as the theme draws it, for menus and settings. */
    public static javafx.scene.Node swatch(String colour, double size) {
        var c = new javafx.scene.shape.Circle(size / 2);
        c.setFill(Color.web(Theme.accent(colour)));
        return c;
    }
}
