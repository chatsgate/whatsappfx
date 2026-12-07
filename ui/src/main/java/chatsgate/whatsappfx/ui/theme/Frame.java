package chatsgate.whatsappfx.ui.theme;

import module java.base;

import static chatsgate.whatsappfx.ui.theme.Oklch.*;

/**
 * The tinted frame of the chats window (PRP 0010, alternative B, approved): bar, rail, chat list and keys line wear a wash of the
 * number's colour and the chat sits in it as a card. The wash and its shades are the values of the approved sketch (001004):
 * dark, 15 per cent of the accent over the window's graphite; light, a pale tint in the same hue. Also the shading of the depth
 * (V2) and the menus, which the sketch gives as fixed values.
 */
final class Frame {

    static final String WHITE = "#ffffff", BLACK = "#000000";

    private Frame() {}

    static void fill(Map<String, String> r, boolean dark) {
        var acc = r.get("acc");
        var darkWash = mix(Oklch.ok(.205, Roles.DEFAULT_C, Roles.NH), acc, 0.15);
        var f = dark ? darkWash : ok(0.90, 0.045, hue(darkWash));
        r.put("wash", f);
        r.put("washHover", mix(f, WHITE, dark ? 0.05 : 0.40));
        r.put("washSel", mix(f, WHITE, dark ? 0.10 : 0.72));
        r.put("washChip", mix(f, WHITE, dark ? 0.08 : 0.60));
        r.put("washFkey", mix(f, WHITE, dark ? 0.10 : 0.65));
        r.put("washSearch", dark ? mix(f, BLACK, 0.38) : WHITE);
        r.put("washMuted", dark ? mix(f, WHITE, 0.70) : mix(f, BLACK, 0.64));
        r.put("washIcon", dark ? mix(f, WHITE, 0.70) : mix(f, BLACK, 0.62));
        r.put("cardEdgeLine", dark ? "rgba(0,0,0,0.45)" : "rgba(0,0,0,0.10)");
        r.put("cardDrop", dark ? "rgba(0,0,0,0.40)" : "rgba(0,0,0,0.12)");
        r.put("hi", dark ? "rgba(255,255,255,0.06)" : "rgba(255,255,255,0.90)");
        r.put("hiOut", dark ? "rgba(255,255,255,0.14)" : "rgba(255,255,255,0.70)");
        r.put("lo", dark ? "rgba(0,0,0,0.45)" : "rgba(0,0,0,0.16)");
        r.put("cardShadow", dark ? "rgba(0,0,0,0.55)" : "rgba(0,0,0,0.18)");
        r.put("inner", dark ? "rgba(0,0,0,0.45)" : "rgba(0,0,0,0.10)");
        r.put("pop", dark ? "#2a2c30" : WHITE);
        r.put("popSel", dark ? "#36383d" : "#eceef1");
        r.put("popLine", dark ? "rgba(255,255,255,0.12)" : "rgba(0,0,0,0.10)");
        r.put("warn", dark ? "#3a2f12" : "#fff1cc");
        r.put("warnText", dark ? "#f3d58a" : "#6b4a00");
        r.put("danger", dark ? "#5c1a28" : "#fde2e7");
        r.put("dangerText", dark ? "#ffd0da" : "#98002a");
        r.put("link", dark ? "#53bdeb" : "#0a5c99");
        r.put("scroll", dark ? "#3a3c40" : "#c4c6ca");
        r.put("strike", dark ? "#e5534b" : "#c62f28");
        r.put("disc", dark ? "#6a7175" : "#c8cbcf");
        r.put("figure", dark ? "#d1d7db" : "#f7f8fa");
    }
}
