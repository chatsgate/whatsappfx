package chatsgate.whatsappfx.ui.theme;

import module java.base;

/**
 * The colour arithmetic of the theme sketch (PRP 000Z, round 2), in the same steps, so the app shows the colours the sketch was
 * approved with: OKLCH to sRGB with chroma reduced until it fits, an sRGB mix as JavaFX's Color.interpolate does it, and the WCAG
 * contrast ratio. Colours are {@code #rrggbb} strings.
 */
public final class Oklch {

    private Oklch() {}

    static double[] parse(String hex) {
        var h = hex.startsWith("#") ? hex.substring(1) : hex;
        return new double[]{Integer.parseInt(h.substring(0, 2), 16) / 255.0, Integer.parseInt(h.substring(2, 4), 16) / 255.0, Integer.parseInt(h.substring(4, 6), 16) / 255.0};
    }

    static String hex(double[] c) {
        var sb = new StringBuilder("#");
        for (var v : c) sb.append(String.format("%02x", Math.round(clamp(v) * 255)));
        return sb.toString();
    }

    static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    static double lin(double c) { return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); }

    static double gam(double c) { return c <= 0.0031308 ? 12.92 * c : 1.055 * Math.pow(c, 1 / 2.4) - 0.055; }

    /** Lightness, chroma and hue (degrees) of a colour. */
    public static double[] lch(String hex) {
        var p = parse(hex);
        double r = lin(p[0]), g = lin(p[1]), b = lin(p[2]);
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b), m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b),
                s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        double L = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s, A = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
                B = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s;
        var h = Math.atan2(B, A) * 180 / Math.PI;
        return new double[]{L, Math.hypot(A, B), h < 0 ? h + 360 : h};
    }

    public static double hue(String hex) { return lch(hex)[2]; }

    static double[] linear(double L, double C, double H) {
        double a = C * Math.cos(H * Math.PI / 180), b = C * Math.sin(H * Math.PI / 180);
        double l = Math.pow(L + 0.3963377774 * a + 0.2158037573 * b, 3), m = Math.pow(L - 0.1055613458 * a - 0.0638541728 * b, 3),
                s = Math.pow(L - 0.0894841775 * a - 1.2914855480 * b, 3);
        return new double[]{4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
                -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s};
    }

    static boolean inGamut(double[] c) {
        for (var v : c) if (v < -1e-4 || v > 1 + 1e-4) return false;
        return true;
    }

    /** OKLCH to #rrggbb; a colour outside sRGB keeps its lightness and hue and loses chroma until it fits. */
    public static String ok(double L, double C, double H) {
        var c = linear(L, C, H);
        if (!inGamut(c)) {
            double lo = 0, hi = C;
            for (var i = 0; i < 24; i++) {
                var mid = (lo + hi) / 2;
                if (inGamut(linear(L, mid, H))) lo = mid; else hi = mid;
            }
            c = linear(L, lo, H);
        }
        return hex(new double[]{gam(clamp(c[0])), gam(clamp(c[1])), gam(clamp(c[2]))});
    }

    /** {@code a} moved {@code t} of the way to {@code b}, per sRGB channel. */
    public static String mix(String a, String b, double t) {
        double[] x = parse(a), y = parse(b);
        return hex(new double[]{x[0] + (y[0] - x[0]) * t, x[1] + (y[1] - x[1]) * t, x[2] + (y[2] - x[2]) * t});
    }

    /** The colour with an alpha, as CSS writes it. */
    public static String alpha(String hex, double a) {
        var p = parse(hex);
        return "rgba(" + Math.round(p[0] * 255) + "," + Math.round(p[1] * 255) + "," + Math.round(p[2] * 255) + "," + trim(a) + ")";
    }

    static String trim(double a) {
        var s = String.valueOf(a);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /** {@code rgba(...)} painted over an opaque colour, as #rrggbb; an opaque colour comes back as it is. */
    public static String over(String colour, String behind) {
        if (!colour.startsWith("rgba")) return colour;
        var v = colour.substring(5, colour.length() - 1).split(",");
        var a = Double.parseDouble(v[3].strip());
        var b = parse(behind);
        return hex(new double[]{Integer.parseInt(v[0].strip()) / 255.0 * a + b[0] * (1 - a), Integer.parseInt(v[1].strip()) / 255.0 * a + b[1] * (1 - a),
                Integer.parseInt(v[2].strip()) / 255.0 * a + b[2] * (1 - a)});
    }

    static double luminance(String hex) {
        var p = parse(hex);
        return 0.2126 * lin(p[0]) + 0.7152 * lin(p[1]) + 0.0722 * lin(p[2]);
    }

    /** WCAG contrast of two opaque colours. */
    public static double ratio(String a, String b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }
}
