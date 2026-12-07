package chatsgate.whatsappfx.ui.compose;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A draft or a message being edited goes into the reply box and, sent untouched, comes out exactly as it came in (PRP 0012). */
class WaDraftTest {

    static final List<String> SAMPLES = List.of(
            "*bold* _italic_ ~strike~ ```mono```",
            "Hello 👋 *Asha*! See you at 9.",
            "snake_case_name and @john_doe_99",
            "5 * 3 = 15, 2^3, a ~ b",
            "*unclosed bold and _unclosed italic",
            "_a_b_ and *a*b*",
            "# not a heading",
            "> a quote\n> two lines",
            ">> looks like a comment",
            "- milk\n- eggs\n- bread",
            "* one\n* two",
            "+ plus is not a list in WhatsApp",
            "1. first\n2. second",
            "1. first\n1. again",
            "3) three",
            "Para one\n\nPara two\n\n\nPara three",
            "line one\nline two",
            "price $5 & up <3 [link](not one) <b>x</b>",
            "C:\\Users\\x\\file.txt and a\\",
            "```\nmulti\nline\n```",
            "~~~",
            "---",
            "^^not highlighted^^",
            "*bold with _italic_ inside*",
            "https://example.org/a_b_c?x=1&y=2",
            "Family 👨‍👩‍👧 नमस्ते *दोस्त*",
            "- a\nnot in the list",
            "1. a\n   - nested");

    @Test
    void sentBackUnchanged() {
        for (var wa : SAMPLES) assertEquals(wa.strip(), WaText.of(WaDraft.markdown(wa)), () -> "draft: " + wa.replace("\n", "\\n") + "  markdown: " + WaDraft.markdown(wa).replace("\n", "\\n"));
    }

    @Test
    void formattingIsShownWhenItSurvives() {
        assertTrue(WaDraft.markdown("*bold* _it_ ~st~").contains("**bold**"));
        assertTrue(WaDraft.markdown("*bold* _it_ ~st~").contains("~~st~~"));
        assertEquals("- milk\n- eggs", WaDraft.markdown("- milk\n- eggs"));
        assertTrue(WaDraft.markdown("snake_case").contains("\\_"), "a literal underscore is held literally");
    }

    @Test
    void emptyStaysEmpty() {
        assertEquals("", WaDraft.markdown(""));
        assertEquals("", WaDraft.markdown(null));
        assertEquals("", WaDraft.markdown("  \n "));
    }
}
