package chatsgate.whatsappfx.ui.compose;

import org.junit.jupiter.api.Test;
import prosefx.core.commands.Basic;
import prosefx.core.commands.Commands;
import prosefx.core.editor.EditorModel;
import prosefx.core.pm.Pm;
import prosefx.core.schema.EditorSchema;
import prosefx.markdown.Lossless;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What the person does in the reply box, done to the editor's own model (no window needed), then sent: the Markdown the editor writes
 * after an edit is the dialect the converter must read (PRP 0012).
 */
class EditorDialectTest {

    static void sent(String expected, Consumer<EditorModel> typing) {
        var m = new EditorModel(Lossless.read(""));
        typing.accept(m);
        var md = Lossless.write(m.state().getDoc());
        assertEquals(expected, WaText.of(md), () -> "editor wrote: " + md.replace("\n", "\\n"));
    }

    @Test
    void toolbarMarks() {
        sent("Hello *world*", m -> { m.type("Hello "); m.run(Commands.bold); m.type("world"); });
        sent("_soft_ words", m -> { m.run(Commands.italic); m.type("soft"); m.run(Commands.italic); m.type(" words"); });
        sent("~old~ new", m -> { m.run(Basic.toggleMark(EditorSchema.STRIKE)); m.type("old"); m.run(Basic.toggleMark(EditorSchema.STRIKE)); m.type(" new"); });
        sent("run ```ls -la``` here", m -> { m.type("run "); m.run(Basic.toggleMark(EditorSchema.CODE)); m.type("ls -la"); m.run(Basic.toggleMark(EditorSchema.CODE)); m.type(" here"); });
        sent("*_both_* end", m -> { m.run(Commands.bold); m.run(Commands.italic); m.type("both"); m.run(Commands.italic); m.run(Commands.bold); m.type(" end"); });
    }

    /** Text typed first, then a range chosen (document positions: the paragraph's text starts at 1) and marked. */
    static Consumer<EditorModel> mark(String text, int from, int to, prosefx.core.commands.Command c) {
        return m -> { m.type(text); m.select(Pm.text(m.state().getDoc(), from, to)); m.run(c); };
    }

    @Test
    void selectionsMarked() {
        sent("*bold* text", mark("bold text", 1, 6, Commands.bold));
        sent("say _soft_ now", mark("say soft now", 4, 10, Commands.italic));
        sent("unbelievable", mark("unbelievable", 3, 9, Commands.bold));
        sent("the *end*", mark("the end", 4, 8, Commands.bold));
    }

    @Test
    void typedShortcuts() {
        sent("a *b* c", m -> { for (var ch : "a **b** c".split("")) m.type(ch); });
        sent("an _it_ word", m -> { for (var ch : "an _it_ word".split("")) m.type(ch); });
        sent("x ~gone~ y", m -> { for (var ch : "x ~~gone~~ y".split("")) m.type(ch); });
    }

    @Test
    void literalCharactersTypedAsText() {
        sent("*star* habits stay", m -> { for (var ch : "*star* habits stay".split("")) m.type(ch); });
        sent("snake_case_name and file_v2_final", m -> { for (var ch : "snake_case_name and file_v2_final".split("")) m.type(ch); });
        sent("5 * 3 = 15 & 2^3 <3 [x]", m -> { for (var ch : "5 * 3 = 15 & 2^3 <3 [x]".split("")) m.type(ch); });
        sent("C:\\temp\\a_b", m -> { for (var ch : "C:\\temp\\a_b".split("")) m.type(ch); });
        sent("# not a heading?", m -> m.type("# not a heading?"));
        sent("Hi 👋 Asha 🎉", m -> m.type("Hi 👋 Asha 🎉"));
    }

    @Test
    void lineBreaksAndParagraphs() {
        sent("first\nsecond", m -> { m.type("first"); m.run(Commands.hardBreak); m.type("second"); });
        sent("first\n\nsecond", m -> { m.type("first"); m.run(Commands.enter); m.type("second"); });
        sent("*a*\n*b*", m -> { m.run(Commands.bold); m.type("a"); m.run(Commands.hardBreak); m.type("b"); });
    }

    @Test
    void lists() {
        sent("- milk\n- eggs", m -> { for (var ch : "- ".split("")) m.type(ch); m.type("milk"); m.run(Commands.enter); m.type("eggs"); });
        sent("1. one\n2. two", m -> { for (var ch : "1. ".split("")) m.type(ch); m.type("one"); m.run(Commands.enter); m.type("two"); });
        sent("- a\n- b", m -> { m.type("a"); m.run(Commands.bulletList); m.run(Commands.enter); m.type("b"); });
    }
}
