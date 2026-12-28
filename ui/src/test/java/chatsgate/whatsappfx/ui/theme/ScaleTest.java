package chatsgate.whatsappfx.ui.theme;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRP 002W: the look is written once, in {@link Scale} and the theme. A stylesheet or a class that writes a text size, a corner
 * radius, a gradient, a shadow or a colour of its own fails here, unless it is one of the exceptions below, each with its reason.
 */
class ScaleTest {

    static final Path CSS = Path.of("src/main/resources/chatsgate/whatsappfx/ui"), JAVA = Path.of("src/main/java/chatsgate/whatsappfx/ui");

    /** Text sizes outside the scale: file, value, why. */
    static final List<String[]> SIZES = List.of(
            new String[]{"link.css", "42px", "the pairing code is read from the screen and typed on a phone"},
            new String[]{"call.css", "46px", "the initial inside the 96 px face of a call"});

    /** A letter or an emoji drawn to fill a disc or a cell: its size follows that thing's size, not the text scale. */
    static final Set<String> SCALED = Set.of("Faces.java", "EmojiPicker.java");

    /** Classes that hold colours of their own: why. */
    static final Map<String, String> COLOURS = Map.ofEntries(
            Map.entry("AccountIcon.java", "the app's mark, drawn"), Map.entry("AccountIconSvg.java", "the app's mark, drawn"),
            Map.entry("App.java", "the brand colour leasegate's windows take"),
            Map.entry("Look.java", "black or white text on any colour"),
            Map.entry("Avatar.java", "the colours WhatsApp gives people in a group"),
            Map.entry("Faces.java", "a call's faces: the other side blue, and black or white on any colour"),
            Map.entry("CallButton.java", "the fills under the style classes, for a picture taken before the sheet applies"),
            Map.entry("CallWindowKeys.java", "an icon's fill under its style class"), Map.entry("EmptyState.java", "the two level meters, and an icon's fill under its style class"),
            Map.entry("FindBar.java", "an icon's fill under its style class"), Map.entry("Follow.java", "an icon's fill under its style class"),
            Map.entry("Icons.java", "the red strike through a camera that is off"),
            Map.entry("MemoryChip.java", "memory use from calm to alarming: blue, yellow, orange, red"));

    @Test
    void everySheetReadsWithTheScale() throws Exception {
        for (var f : sheets()) assertDoesNotThrow(() -> Scale.apply(Files.readString(f)), f.toString());
    }

    @Test
    void noSheetWritesASizeARadiusAGradientOrAShadowOfItsOwn() throws Exception {
        var bad = new ArrayList<String>();
        for (var f : sheets()) {
            var n = 0;
            for (var line : Files.readAllLines(f)) {
                n++;
                var at = f.getFileName() + ":" + n + " ";
                for (var m = Pattern.compile("-fx-font-size:\\s*([\\d.]+(px)?)").matcher(line); m.find(); )
                    if (!allowed(f, m.group(1))) bad.add(at + "text size " + m.group(1));
                for (var m = Pattern.compile("-fx-(?:background|border)-radius:\\s*([^;]+);").matcher(line); m.find(); )
                    if (Pattern.compile("(?<![\\w$-])[1-9][\\d.]*").matcher(m.group(1)).find()) bad.add(at + "radius " + m.group(1));
                if (line.contains("linear-gradient") || line.contains("radial-gradient")) bad.add(at + "gradient");
                if (line.contains("innershadow(") || line.contains("dropshadow(")) bad.add(at + "shadow outside $raise-1 and $raise-2");
                if (line.contains("-fx-font-family") && !line.contains("$font") && !line.contains("$mono") && !line.contains("$symbol")) bad.add(at + "font family");
            }
        }
        assertEquals(List.of(), bad);
    }

    @Test
    void noClassWritesASizeOrAColourOfItsOwn() throws Exception {
        var bad = new ArrayList<String>();
        try (var all = Files.walk(JAVA)) {
            for (var f : all.filter(p -> p.toString().endsWith(".java") && !p.getParent().endsWith("theme")).toList()) {
                var text = Files.readString(f).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
                var name = f.getFileName().toString();
                if (Pattern.compile("-fx-font-size:\\s*[\\d\"]").matcher(text).find() && !SCALED.contains(name)) bad.add(name + ": a text size");
                if (Pattern.compile("radius:\\s*\\d").matcher(text).find()) bad.add(name + ": a radius");
                if (Pattern.compile("\"#[0-9a-fA-F]{3,8}\"").matcher(text).find() && !COLOURS.containsKey(name)) bad.add(name + ": a colour");
                if (text.contains("new Alert(") || text.contains("TextInputDialog") || text.contains("ChoiceDialog")) bad.add(name + ": a toolkit dialog instead of Ask");
            }
        }
        assertEquals(List.of(), bad);
    }

    static boolean allowed(Path f, String size) {
        return SIZES.stream().anyMatch(e -> f.getFileName().toString().equals(e[0]) && e[1].equals(size));
    }

    static List<Path> sheets() throws IOException {
        try (var all = Files.walk(CSS)) { return all.filter(p -> p.toString().endsWith(".css")).toList(); }
    }
}
