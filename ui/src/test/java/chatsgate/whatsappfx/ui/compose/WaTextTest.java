package chatsgate.whatsappfx.ui.compose;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The reply box's Markdown as the WhatsApp text that is sent (PRP 0012). */
class WaTextTest {

    static void wa(String markdown, String expected) {
        assertEquals(expected, WaText.of(markdown), () -> "from: " + markdown.replace("\n", "\\n"));
    }

    @Test
    void marks() {
        wa("Hello **world**", "Hello *world*");
        wa("Hello __world__", "Hello *world*");
        wa("_italic_ and *also italic*", "_italic_ and _also italic_");
        wa("~~gone~~ now", "~gone~ now");
        wa("use `npm test` now", "use ```npm test``` now");
        wa("`a*b_c`", "```a*b_c```");
        wa("**bold _both_**", "*bold _both_*");
        wa("***both***", "*_both_*");
        wa("_a **b**_", "_a *b*_");
        wa("**a _b** c_", "*a _b* c_");
        wa("**bold `code` bold**", "*bold* ```code``` *bold*");
        wa("^^marked^^ text", "marked text");
    }

    @Test
    void spacesAndWordsAroundMarks() {
        wa("**bold **text", "**bold **text");
        wa("** bold**", "** bold**");
        wa("un**believ**able", "unbelievable");
        wa("**2**nd", "2nd");
        wa("(**bold**)", "(*bold*)");
        wa("**done**.", "*done*.");
        wa("say **hi**, then go", "say *hi*, then go");
    }

    @Test
    void literalAsterisksAndUnderscores() {
        wa("snake_case_name", "snake_case_name");
        wa("@john_doe_99 and O_Neil", "@john_doe_99 and O_Neil");
        wa("my\\_file\\_name.txt", "my_file_name.txt");
        wa("\\*not markdown bold\\*", "*not markdown bold*");
        wa("5 \\* 3 = 15", "5 * 3 = 15");
        wa("5 * 3 * 2", "5 * 3 * 2");
        wa("a \\~ b and c\\^d", "a ~ b and c^d");
        wa("C:\\\\Users\\\\x", "C:\\Users\\x");
        wa("price $5 & up, 50% off <3", "price $5 & up, 50% off <3");
        wa("see https://example.org/a_b_c?x=1&y=2", "see https://example.org/a_b_c?x=1&y=2");
    }

    @Test
    void emoji() {
        wa("Great 👍 **done** 🎉", "Great 👍 *done* 🎉");
        wa("👍**done**", "👍*done*");
        wa("**🎉 party 🎉**", "*🎉 party 🎉*");
        wa("नमस्ते **दोस्त**", "नमस्ते *दोस्त*");
        wa("Family 👨‍👩‍👧 _today_", "Family 👨‍👩‍👧 _today_");
    }

    @Test
    void paragraphsAndLineBreaks() {
        wa("Para one.\n\nPara two.", "Para one.\n\nPara two.");
        wa("a\n\n\nb", "a\n\n\nb");
        wa("line one\nline two", "line one\nline two");
        wa("line one\\\nline two", "line one\nline two");
        wa("line one  \nline two", "line one\nline two");
        wa("**a\\\nb**", "**a\nb**");
        wa("**a**\\\n**b**", "*a*\n*b*");
        wa("\n\n  start\n\n", "start");
        wa("", "");
        wa("   \n ", "");
    }

    @Test
    void headings() {
        wa("# Title\nbody", "*Title*\nbody");
        wa("## **Bold** title\n\nbody", "*Bold title*\n\nbody");
        wa("### Title ###", "*Title*");
        wa("#", "");
    }

    @Test
    void lists() {
        wa("- one\n- two\n- three", "- one\n- two\n- three");
        wa("* one\n* two", "* one\n* two");
        wa("+ one\n+ two", "- one\n- two");
        wa("1. a\n2. b\n3. c", "1. a\n2. b\n3. c");
        wa("1. a\n1. b\n1. c", "1. a\n2. b\n3. c");
        wa("3) x\n4) y", "3. x\n4. y");
        wa("- a\n  - b\n- c", "- a\n  - b\n- c");
        wa("1. a\n   - inner\n2. b", "1. a\n   - inner\n2. b");
        wa("Shopping:\n- **milk**\n- eggs\n\nThanks", "Shopping:\n- *milk*\n- eggs\n\nThanks");
        wa("- one\n\n- two", "- one\n\n- two");
        wa("- first line\n  second line", "- first line\n  second line");
        wa("- \n- b", "-\n- b");
    }

    @Test
    void links() {
        wa("[docs](https://example.org/docs)", "docs (https://example.org/docs)");
        wa("<https://example.org>", "https://example.org");
        wa("[https://example.org/](https://example.org/)", "https://example.org/");
        wa("[example.org](https://example.org)", "example.org");
        wa("mail [me](mailto:a@example.org)", "mail me (mailto:a@example.org)");
        wa("**[docs](https://example.org)** here", "*docs (https://example.org)* here");
    }

    @Test
    void codeBlocksQuotesAndHtml() {
        wa("```java\nint x = 1;\nint y = 2;\n```", "```int x = 1;\nint y = 2;```");
        wa("before\n\n~~~\nraw *text*\n~~~\n\nafter", "before\n\n```raw *text*```\n\nafter");
        wa("```\n```", "");
        wa("> quoted line\n> second", "> quoted line\n> second");
        wa(">> a comment", ">> a comment");
        wa("a<br>b", "a\nb");
        wa("<b>bold</b> text", "bold text");
        wa("![cat](https://example.org/cat.png)", "cat (https://example.org/cat.png)");
        wa("| a | b |\n|---|---|\n| 1 | 2 |", "| a | b |\n|---|---|\n| 1 | 2 |");
    }
}
