package chatsgate.whatsappfx.ui.format;

import org.junit.jupiter.api.Test;

import java.util.List;

import static chatsgate.whatsappfx.ui.format.Run.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PRP 0014: WhatsApp's formatting read as WhatsApp reads it, the awkward cases first. */
class WhatsappFormatTest {

    static List<Run> runs(String line) {
        var blocks = WhatsappFormat.parse(line);
        assertEquals(1, blocks.size(), () -> "one line: " + blocks);
        return blocks.getFirst().runs();
    }

    static void literal(String s) { assertEquals(List.of(Run.of(s, 0)), runs(s), s); }

    @Test
    void wordsWithMarkersInsideStayAsTyped() {
        literal("snake_case_name");
        literal("2*3*4");
        literal("5 * 3 = 15");
        literal("a ~ b ~ c");
        literal("*unclosed bold and _unclosed italic");
        literal("+1 555 0100 and 555-0100");
        literal("price_list_v2_final.xlsx");
        literal("a * not bold*");
        literal("*not bold *");
        literal("**");
        literal("``````");
    }

    @Test
    void marks() {
        assertEquals(List.of(Run.of("bold", BOLD), Run.of(" ", 0), Run.of("it", ITALIC), Run.of(" ", 0), Run.of("gone", STRIKE), Run.of(" ", 0), Run.of("mono", MONO), Run.of(" ", 0), Run.of("code", CODE)),
                runs("*bold* _it_ ~gone~ ```mono``` `code`"));
        assertEquals(List.of(Run.of("both", BOLD | ITALIC), Run.of(" end", 0)), runs("*_both_* end"));
        assertEquals(List.of(Run.of("bold with ", BOLD), Run.of("italic", BOLD | ITALIC), Run.of(" inside", BOLD)), runs("*bold with _italic_ inside*"));
        assertEquals(List.of(Run.of("a_b", ITALIC), Run.of(" and ", 0), Run.of("x*y", BOLD)), runs("_a_b_ and *x*y*"));
        assertEquals(List.of(Run.of("*", 0), Run.of("bold", BOLD), Run.of("*", 0)), runs("**bold**"));
    }

    @Test
    void emojiAndOtherScripts() {
        assertEquals(List.of(Run.of("👍", 0), Run.of("done", BOLD)), runs("👍*done*"));
        assertEquals(List.of(Run.of("नमस्ते ", 0), Run.of("दोस्ते", BOLD), Run.of(" 🙏", 0)), runs("नमस्ते *दोस्ते* 🙏"));
        assertEquals(List.of(Run.of("مرحبا ", 0), Run.of("صديقي", BOLD)), runs("مرحبا *صديقي*"));
        literal("नमस्ते_दोस्ते_जी");
    }

    @Test
    void linksMentionsAndCodeAreWhole() {
        var url = "https://example.org/a_b_c?x=1&y=~2~";
        assertEquals(List.of(Run.of("see ", 0), new Run(url, LINK, url)), runs("see " + url));
        assertEquals(List.of(new Run("https://example.org/x", BOLD | LINK, "https://example.org/x")), runs("*https://example.org/x*"));
        assertEquals(List.of(Run.of("hi ", 0), Run.of("@john_doe_99", MENTION), Run.of(" and ", 0), Run.of("you", ITALIC)), runs("hi @john_doe_99 and _you_"));
        assertEquals(List.of(Run.of("run ", 0), Run.of("*not* _this_", MONO)), runs("run ```*not* _this_```"));
        assertEquals(List.of(Run.of("a*b", CODE), Run.of(" ", 0), Run.of("c", BOLD)), runs("`a*b` *c*"));
    }

    @Test
    void markersDoNotReachOverALineBreak() {
        var b = WhatsappFormat.parse("*one\ntwo*");
        assertEquals(List.of(new Block(Kind.TEXT, 0, null, List.of(Run.of("*one", 0))), new Block(Kind.TEXT, 0, null, List.of(Run.of("two*", 0)))), b);
    }

    @Test
    void lists() {
        var b = WhatsappFormat.parse("Shopping:\n- milk\n* *eggs*\n  - brown\n- bread\n1. one\n2. two\n   - sub");
        assertEquals(new Block(Kind.TEXT, 0, null, List.of(Run.of("Shopping:", 0))), b.get(0));
        assertEquals(new Block(Kind.BULLET, 0, "•", List.of(Run.of("milk", 0))), b.get(1));
        assertEquals(new Block(Kind.BULLET, 0, "•", List.of(Run.of("eggs", BOLD))), b.get(2));
        assertEquals(new Block(Kind.BULLET, 1, "•", List.of(Run.of("brown", 0))), b.get(3));
        assertEquals(new Block(Kind.BULLET, 0, "•", List.of(Run.of("bread", 0))), b.get(4));
        assertEquals(new Block(Kind.NUMBER, 0, "1.", List.of(Run.of("one", 0))), b.get(5));
        assertEquals(new Block(Kind.NUMBER, 0, "2.", List.of(Run.of("two", 0))), b.get(6));
        assertEquals(new Block(Kind.BULLET, 1, "•", List.of(Run.of("sub", 0))), b.get(7));
        assertEquals(Kind.TEXT, WhatsappFormat.parse("-not a list").getFirst().kind());
        assertEquals(Kind.TEXT, WhatsappFormat.parse("- ").getFirst().kind());
        assertEquals(Kind.TEXT, WhatsappFormat.parse("3) three").getFirst().kind());
    }

    @Test
    void quotesAndCodeBlocks() {
        var b = WhatsappFormat.parse("> said *this*\n>> not a quote\n```\nint x = a*b*c;\n_y_\n```\nafter");
        assertEquals(new Block(Kind.QUOTE, 0, null, List.of(Run.of("said ", 0), Run.of("this", BOLD))), b.get(0));
        assertEquals(Kind.TEXT, b.get(1).kind());
        assertEquals(new Block(Kind.CODE, 0, null, List.of(Run.of("int x = a*b*c;\n_y_", MONO))), b.get(2));
        assertEquals(new Block(Kind.TEXT, 0, null, List.of(Run.of("after", 0))), b.get(3));
    }

    @Test
    void plainAndOneLine() {
        var text = "*Shopping* for _Saturday_:\n- milk\n  - eggs 🥚\n1. ~bread~\n> quoted\n\nSee @Meera at\t9";
        assertEquals("Shopping for Saturday:\n• milk\n  • eggs 🥚\n1. bread\nquoted\n\nSee @Meera at\t9", WhatsappFormat.plain(text));
        assertEquals("Shopping for Saturday: • milk • eggs 🥚 1. bread quoted See @Meera at 9", WhatsappFormat.oneLine(text));
        assertEquals("", WhatsappFormat.oneLine(null));
        assertEquals("snake_case 2*3", WhatsappFormat.oneLine("snake_case   2*3"));
    }
}
