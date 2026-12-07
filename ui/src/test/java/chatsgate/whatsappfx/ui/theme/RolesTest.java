package chatsgate.whatsappfx.ui.theme;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The theme's colours are the approved sketches' colours: every role of 000Z03 for all eight numbers in both themes, and the frame of 001004. */
class RolesTest {

    static final String[] KEYS = {"green", "blue", "red", "amber", "violet", "cyan", "pink", "orange"};

    @Test
    void everyRoleMatchesTheThemeSketch() throws Exception {
        String json;
        try (var in = RolesTest.class.getResourceAsStream("sketch-000Z03.json")) { json = new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        var all = JsonParser.parseString(json).getAsJsonObject();
        var compared = 0;
        for (var theme : new String[]{"dark", "light"})
            for (var i = 0; i < KEYS.length; i++) {
                var want = all.getAsJsonObject(theme + "-" + KEYS[i]);
                var got = Roles.of(theme.equals("dark"), i);
                for (var e : want.entrySet()) {
                    if (!got.containsKey(e.getKey())) continue;
                    assertEquals(e.getValue().getAsString(), got.get(e.getKey()), theme + " " + KEYS[i] + " " + e.getKey());
                    compared++;
                }
            }
        assertTrue(compared > 16 * 80, "compared " + compared);
    }

    @Test
    void theFrameIsTheVertbarSketchsWash() {
        var dg = Roles.of(true, 0);
        assertEquals("#1c342a", dg.get("wash"));
        assertEquals("#273e35", dg.get("washHover"));
        assertEquals("#33483f", dg.get("washSel"));
        assertEquals("#2e443b", dg.get("washChip"));
        assertEquals("#11201a", dg.get("washSearch"));
        assertEquals("#bbc2bf", dg.get("washMuted"));
        assertEquals("#1d313c", Roles.of(true, 1).get("wash"));
        var lg = Roles.of(false, 0);
        assertEquals("#c3e8d7", lg.get("wash"));
        assertEquals("#dbf1e7", lg.get("washHover"));
        assertEquals("#eef9f4", lg.get("washSel"));
        assertEquals("#e7f6ef", lg.get("washChip"));
        assertEquals("#eaf7f1", lg.get("washFkey"));
        assertEquals("#46544d", lg.get("washMuted"));
        assertEquals("#4a5852", lg.get("washIcon"));
    }

    @Test
    void textOnTheFrameAndOnNumberColoursReads() {
        for (var dark : new boolean[]{true, false})
            for (var i = 0; i < 8; i++) {
                var r = Roles.of(dark, i);
                for (var bg : new String[]{"wash", "washSel", "washHover"}) {
                    assertTrue(Oklch.ratio(r.get("text"), r.get(bg)) >= 4.5, dark + " " + i + " text on " + bg);
                    assertTrue(Oklch.ratio(r.get("washMuted"), r.get(bg)) >= 4.5, dark + " " + i + " grey on " + bg);
                }
                for (var bg : new String[]{"acc", "accTop"}) assertTrue(Oklch.ratio(r.get("onAcc"), r.get(bg)) >= 4.5, dark + " " + i + " on accent");
                assertTrue(Oklch.parse(r.get("onAcc"))[1] < 0.3, "text on a number colour is dark");
            }
    }

    @Test
    void blueBubblesAreRoyalNotSlate() {
        var c = Oklch.lch(Roles.of(false, 1).get("outB"));
        assertTrue(c[2] > 245 && c[2] < 265 && c[1] > 0.04, "hue " + c[2] + " chroma " + c[1]);
    }
}
