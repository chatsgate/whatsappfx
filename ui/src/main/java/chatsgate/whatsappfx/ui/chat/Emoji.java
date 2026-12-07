package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.emoji.EmojiImages;
import javafx.scene.Node;
import javafx.scene.image.ImageView;
import javafx.scene.text.Text;

import module java.base;

/**
 * Emoji in colour (PRP 0016): each emoji of a run is drawn as its picture ({@link EmojiImages}), sized to the text around it; one the
 * pictures lack falls back to the Segoe UI Emoji font (JavaFX's own fallback font lacks newer emoji, which drew as empty boxes). A
 * joiner, variation selector or keycap mark only continues an emoji run: Indic scripts use the joiner inside ordinary text, and
 * splitting there would break their shaping.
 */
final class Emoji {

    static final String FONT = "-fx-font-family: 'Segoe UI Emoji';";
    static final Pattern SIZE = Pattern.compile("-fx-font-size:\\s*([0-9.]+)px");

    private Emoji() {}

    static boolean base(int cp) {
        return cp >= 0x1F000 && cp <= 0x1FAFF || cp >= 0x2600 && cp <= 0x27BF || cp >= 0x2B00 && cp <= 0x2BFF
                || cp >= 0x231A && cp <= 0x231B || cp >= 0x23E9 && cp <= 0x23FA;
    }

    static boolean extender(int cp) {
        return cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 || cp >= 0x1F3FB && cp <= 0x1F3FF || cp >= 0xE0020 && cp <= 0xE007F;
    }

    static List<Node> texts(String s, String style) {
        var out = new ArrayList<Node>();
        var run = new StringBuilder();
        var inEmoji = false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            var emoji = base(cp) || inEmoji && extender(cp);
            if (emoji != inEmoji && !run.isEmpty()) {
                add(run.toString(), style, inEmoji, out);
                run.setLength(0);
            }
            inEmoji = emoji;
            run.appendCodePoint(cp);
        }
        if (!run.isEmpty() || out.isEmpty()) add(run.toString(), style, inEmoji, out);
        return out;
    }

    /** A run of emoji as pictures, one per emoji (an emoji with its joiners, skin tone or flag pair is one); text as text. */
    static void add(String run, String style, boolean emoji, List<Node> out) {
        if (!emoji) { out.add(text(run, style)); return; }
        var it = BreakIterator.getCharacterInstance();
        it.setText(run);
        var size = size(style);
        for (int a = it.first(), b = it.next(); b != BreakIterator.DONE; a = b, b = it.next()) {
            var one = run.substring(a, b);
            var img = EmojiImages.of(one);
            if (img == null) { out.add(text(one, style + FONT)); continue; }
            var v = new ImageView(img);
            v.setFitWidth(size * 1.25);
            v.setFitHeight(size * 1.25);
            v.setSmooth(true);
            v.setTranslateY(size * 0.22); // its foot a little below the baseline, where an emoji glyph sits
            v.setAccessibleText(one);
            out.add(v);
        }
    }

    static Text text(String s, String style) {
        var t = new Text(s);
        t.setStyle(style);
        return t;
    }

    /** The text's size from its style, in px (14 when none is given). */
    static double size(String style) {
        var m = SIZE.matcher(style);
        var px = 14.0;
        while (m.find()) px = Double.parseDouble(m.group(1));
        return px;
    }
}
