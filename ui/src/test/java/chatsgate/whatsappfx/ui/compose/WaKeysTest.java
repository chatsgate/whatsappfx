package chatsgate.whatsappfx.ui.compose;

import org.junit.jupiter.api.Test;
import prosefx.core.commands.Commands;
import prosefx.core.editor.EditorModel;
import prosefx.markdown.Lossless;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PRP 0014: Shift+Enter and typed WhatsApp marks in the reply box, on the editor's model, and what is then sent. */
class WaKeysTest {

    static void sent(String expected, Consumer<EditorModel> typing) {
        var m = new EditorModel(Lossless.read(""));
        typing.accept(m);
        assertEquals(expected, out(m), () -> "editor wrote: " + Lossless.write(m.state().getDoc()).replace("\n", "\\n"));
    }

    /** What RichCompose sends. */
    static String out(EditorModel m) { return WaText.of(Lossless.write(m.state().getDoc()), WaKeys.tight(m.state().getDoc())); }

    /** Typed one character at a time, through the WhatsApp marks first, as the window's filter does. */
    static void keys(EditorModel m, String s) {
        s.codePoints().mapToObj(Character::toString).forEach(ch -> { if (!WaKeys.typed(m, ch)) m.type(ch); });
    }

    static Consumer<EditorModel> lines(String... parts) {
        return m -> { for (var i = 0; i < parts.length; i++) { if (i > 0) WaKeys.shiftEnter(m); keys(m, parts[i]); } };
    }

    @Test
    void shiftEnterInAListMakesTheNextItem() {
        sent("- milk\n- eggs\n- bread", lines("- milk", "eggs", "bread"));
        sent("1. one\n2. two\n3. three", lines("1. one", "two", "three"));
        sent("- a\n- b", lines("* a", "b")); // the editor's list from "* " is written with "- ", which WhatsApp reads the same
    }

    @Test
    void shiftEnterOnAnEmptyItemLeavesTheList() {
        var m = new EditorModel(Lossless.read(""));
        lines("- milk", "eggs", "").accept(m);
        WaKeys.shiftEnter(m);
        keys(m, "That is all");
        assertEquals("- milk\n- eggs\nThat is all", out(m), () -> "editor wrote: " + Lossless.write(m.state().getDoc()).replace("\n", "\\n"));
        var n = new EditorModel(Lossless.read(""));
        lines("1. one", "two", "", "").accept(n);
        keys(n, "after");
        assertEquals("1. one\n2. two\nafter", out(n), "out of a numbered list too");
    }

    @Test
    void tabMakesASubItem() {
        sent("- fruit\n  - apples\n  - pears\n- bread", m -> {
            lines("- fruit", "apples").accept(m);
            m.run(Commands.indent);
            lines("", "pears", "", "").accept(m);
            keys(m, "bread");
        });
    }

    @Test
    void shiftEnterOnLinesTypedAsItemsOrQuotes() {
        sent("Shopping:\n- milk\n- eggs", lines("Shopping:", "- milk", "eggs"));
        sent("Steps:\n9. nine\n10. ten", lines("Steps:", "9. nine", "ten"));
        sent("Who said:\n> to be\n> or not", lines("Who said:", "> to be", "or not"));
        sent("Shopping:\n- milk\nthat is all", m -> { lines("Shopping:", "- milk", "", "").accept(m); keys(m, "that is all"); });
        sent("one\ntwo", lines("one", "two"));
    }

    @Test
    void typedWhatsappMarks() {
        sent("a *b* c", m -> keys(m, "a *b* c"));
        sent("x ~gone~ y", m -> keys(m, "x ~gone~ y"));
        sent("run ```ls -la``` here", m -> keys(m, "run ```ls -la``` here"));
        sent("*_both_* end", m -> keys(m, "*_both_* end"));
        sent("a *b* c", m -> keys(m, "a **b** c"));
        sent("x ~gone~ y", m -> keys(m, "x ~~gone~~ y"));
    }

    @Test
    void literalMarkersStayLiteral() {
        sent("snake_case_name and 2*3*4", m -> keys(m, "snake_case_name and 2*3*4"));
        sent("5 * 3 = 15 and a ~ b", m -> keys(m, "5 * 3 = 15 and a ~ b"));
        sent("*a b *", m -> keys(m, "*a b *"));
        var m = new EditorModel(Lossless.read(""));
        keys(m, "x*y");
        assertFalse(WaKeys.typed(m, "*"), "a closing * right after a letter that opened inside a word is not a mark");
    }
}
