package chatsgate.whatsappfx.ui.theme;

import module java.base;

import static chatsgate.whatsappfx.ui.theme.Oklch.*;

/** The sketch's recipe language: a neutral grey of lightness L (hue 265), a colour in the number's hue, in the bubble hue, in a fixed hue. */
final class Recipe {

    final Map<String, String> r;
    final double hue, bubble;
    final boolean blue;

    Recipe(Map<String, String> r, double hue, double bubble, boolean blue) {
        this.r = r;
        this.hue = hue;
        this.bubble = bubble;
        this.blue = blue;
    }

    void n(String k, double L) { r.put(k, ok(L, Roles.DEFAULT_C, Roles.NH)); }
    void n(String k, double L, double C) { r.put(k, ok(L, C, Roles.NH)); }
    void own(String k, double L, double C) { r.put(k, ok(L, C, hue)); }
    void bub(String k, double L, double C) { r.put(k, ok(L, C, bubble)); }
    void at(String k, double L, double C, double H) { r.put(k, ok(L, C, H)); }
    void put(String k, String v) { r.put(k, v); }
    String get(String k) { return r.get(k); }
    String acc() { return r.get("acc"); }
}
