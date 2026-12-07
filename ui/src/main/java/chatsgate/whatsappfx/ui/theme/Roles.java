package chatsgate.whatsappfx.ui.theme;

import module java.base;

import static chatsgate.whatsappfx.ui.theme.Oklch.*;

/**
 * Every colour of the blend theme (PRP 000Z round 2: the V2 depth with the V4 eight number colours) for one theme and one number,
 * computed the way the approved sketch computes it: neutral graphite surfaces in hue 265, the number's own hue for its accent, and
 * a bubble hue per colour (blue pushed to royal so it never reads slate). Keys are the sketch's role names.
 */
public final class Roles {

    public static final List<String> NAMES = List.of("Green", "Blue", "Red", "Amber", "Violet", "Cyan", "Pink", "Orange");
    static final double[] HUE = {155, 232, 25, 78, 300, 188, 350, 52};
    static final double[] BUBBLE_HUE = {155, 255, 25, 68, 300, 200, 355, 48};
    static final double NH = 265, DEFAULT_C = 0.006;

    private Roles() {}

    /** The accent of palette colour {@code i}, as the sketch's eight. */
    public static String accent(int i) { return ok(0.78, 0.17, HUE[i]); }

    /** The roles for palette colour {@code i}. */
    public static Map<String, String> of(boolean dark, int i) {
        return of(dark, accent(i), BUBBLE_HUE[i], i == 1);
    }

    /** The roles for any accent: its bubbles in {@code bubbleHue}; {@code blue} makes the other speaker of a call green. */
    public static Map<String, String> of(boolean dark, String acc, double bubbleHue, boolean blue) {
        var r = new LinkedHashMap<String, String>();
        r.put("acc", acc);
        var s = new Recipe(r, hue(acc), bubbleHue, blue);
        if (dark) Dark.fill(s); else Light.fill(s);
        ChatTones.fill(s, dark);
        for (var k : new String[][]{{"cap", "head"}, {"cardEdge", "acc"}, {"callChat", "chat"}, {"callHead", "head"}, {"callOut", "outT"},
                {"callText", "text"}, {"callDim", "muted"}, {"callLine", "line"}, {"settingsBg", "chat"}}) r.put(k[0], r.get(k[1]));
        r.put("traySel", alpha(acc, 0.16));
        r.put("accTop", accTop(acc));
        r.put("capText", textOn(r.get("head")));
        Frame.fill(r, dark);
        CallTones.fill(r, dark);
        return r;
    }

    static String accTop(String acc) {
        var c = lch(acc);
        return ok(Math.min(0.95, c[0] + 0.07), c[1], c[2]);
    }

    /** Black or white, whichever reads better: the text of a dialog's system title bar. */
    static String textOn(String hex) {
        var p = parse(hex);
        return 0.2126 * p[0] + 0.7152 * p[1] + 0.0722 * p[2] > 0.55 ? "#0b1a12" : "#fafafa";
    }
}
