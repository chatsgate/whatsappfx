package chatsgate.whatsappfx.ui.compose;

import chatsgate.whatsappfx.ui.format.WhatsappFormat;
import com.atlassian.prosemirror.model.Fragment;
import com.atlassian.prosemirror.model.Node;
import prosefx.core.commands.Commands;
import prosefx.core.editor.EditorModel;
import prosefx.core.rules.InputRule;

import module java.base;

import static prosefx.core.schema.EditorSchema.*;

/**
 * The reply box's keys as WhatsApp has them (PRP 0014), on the editor's model so they are tested without a window. Shift+Enter in a
 * list makes the next item (on an empty item it leaves the list); on a line typed as an item or a quote ("- ", "* ", "3. ", "> ")
 * it starts the next line with the next marker (on a line holding only the marker it takes the marker away); elsewhere it is a line
 * break. Typing WhatsApp's closing *, ~ or ``` marks what is between, as the editor's own ** and ~~ do.
 */
final class WaKeys {

    static final String BREAK = "￼";
    static final Pattern LINE = Pattern.compile("^([ \\t]*)(?:([-*])|(\\d{1,9})\\.|(>))[ \\t]+");
    static final Map<Character, Pattern> CLOSING = Map.of(
            '*', closing("\\*"), '~', closing("~"),
            '`', Pattern.compile("(?:^|[^`])```([^`" + BREAK + "](?:[^`" + BREAK + "]*[^`" + BREAK + "])?)```$"));

    private WaKeys() {}

    /** One WhatsApp marker on each side, no space just inside, nothing before the opening one that is part of a word. */
    static Pattern closing(String m) {
        var not = "[^" + m + "\\s" + BREAK + "]";
        return Pattern.compile("(?:^|[^\\p{L}\\p{N}\\p{M}" + m + "])" + m + "(" + not + "(?:[^" + m + BREAK + "]*" + not + ")?)" + m + "$");
    }

    static boolean shiftEnter(EditorModel m) {
        var from = m.state().getSelection().get_from();
        var p = from.getParent();
        if (!p.isTextblock() || verbatim(p)) return m.run(Commands.hardBreak);
        if (from.getDepth() >= 2 && from.node(-1).getType() == LIST_ITEM) return listEnter(m);
        var text = p.textBetween(0, p.getContent().getSize(), null, BREAK);
        var off = from.getParentOffset();
        var start = off == 0 ? 0 : text.lastIndexOf(BREAK, off - 1) + 1;
        var end = text.indexOf(BREAK, off);
        var line = text.substring(start, end < 0 ? text.length() : end);
        var mk = LINE.matcher(line);
        if (!mk.find()) return m.run(Commands.hardBreak);
        var tr = m.state().getTr();
        if (mk.end() == line.length()) tr.delete(from.start(null) + start, from.start(null) + start + line.length());
        else {
            var next = mk.group(2) != null ? mk.group(2) + " " : mk.group(3) != null ? (Long.parseLong(mk.group(3)) + 1) + ". " : "> ";
            tr.replaceSelectionWith(HARD_BREAK.create(null, (Fragment) null, null), true);
            tr.insertText(mk.group(1) + next, null, null);
        }
        m.dispatch(tr.scrollIntoView());
        return true;
    }

    /**
     * Which top-level blocks, counted as the Markdown holds them (empty paragraphs are not written), were typed straight after leaving
     * a list ({@link #listEnter}): they are sent on the next line. The Markdown itself needs a blank line there, or the line would
     * read back as part of the last item.
     */
    static Set<Integer> tight(Node doc) {
        var out = new HashSet<Integer>();
        var k = 0;
        for (var i = 0; i < doc.getChildCount(); i++) {
            var n = doc.child(i);
            if (n.getType() == PARAGRAPH && !verbatim(n) && n.getContent().getSize() == 0) continue;
            if ("".equals(n.getAttrs().get("gap")) && n.getType() == PARAGRAPH && i > 0) {
                var prev = doc.child(i - 1).getType();
                if (prev == BULLET_LIST || prev == ORDERED_LIST) out.add(k);
            }
            k++;
        }
        return out;
    }

    /**
     * The editor's Enter in a list: the next item, or out of the list from an empty last one. The line after a list it left is
     * marked to follow it directly, as in WhatsApp, not after the blank line the Markdown needs there ({@link #tight}).
     */
    static boolean listEnter(EditorModel m) {
        if (!m.run(Commands.enter)) return false;
        var at = m.state().getSelection().get_from();
        var p = at.getParent();
        if (at.getDepth() != 1 || p.getType() != PARAGRAPH || p.getContent().getSize() != 0 || at.index(0) == 0) return true;
        var before = m.state().getDoc().child(at.index(0) - 1).getType();
        if (before != BULLET_LIST && before != ORDERED_LIST) return true;
        var attrs = new HashMap<String, Object>(p.getAttrs());
        attrs.put("gap", "");
        var tr = m.state().getTr();
        tr.setNodeMarkup(at.before(null), null, attrs, null);
        m.dispatch(tr);
        return true;
    }

    /** A typed closing *, ~ or ` that completes a WhatsApp mark: the mark is made and the character is not typed. */
    static boolean typed(EditorModel m, String ch) {
        if (ch == null || ch.length() != 1 || !CLOSING.containsKey(ch.charAt(0))) return false;
        var state = m.state();
        var sel = state.getSelection();
        if (!sel.getEmpty()) return false;
        var from = sel.get_from();
        var p = from.getParent();
        if (!p.isTextblock() || verbatim(p) || CODE.isInSet(from.marks()) != null) return false;
        var off = from.getParentOffset();
        var size = p.getContent().getSize();
        var after = off < size ? p.textBetween(off, off + 1, null, BREAK) : "";
        if (!after.isEmpty() && WhatsappFormat.wordChar(after.codePointAt(0))) return false;
        var before = p.textBetween(Math.max(0, off - 500), off, null, BREAK) + ch;
        var mt = CLOSING.get(ch.charAt(0)).matcher(before);
        if (!mt.find()) return false;
        var shift = from.getPos() - (before.length() - 1);
        var type = switch (ch.charAt(0)) { case '*' -> STRONG; case '~' -> STRIKE; default -> CODE; };
        var tr = InputRule.mark(type, ch.equals("`") ? 3 : 1).apply(state, mt, i -> shift + i, from.getPos());
        if (tr == null) return false;
        // what is typed next is plain again: the marks of the text just closed are not carried on (an italic inside the bold too)
        var kept = tr.getStoredMarks() != null ? tr.getStoredMarks() : tr.getSelection().get_head().marks();
        tr.ensureMarks(kept.stream().filter(k -> !List.of(STRONG, EM, STRIKE, CODE).contains(k.getType())).toList());
        m.dispatch(tr);
        return true;
    }

    /** Tab moves on to the next control, unless it indents a list item or is typed into a code block. */
    static boolean tabLeaves(EditorModel m) {
        var from = m.state().getSelection().get_from();
        if (verbatim(from.getParent())) return false;
        for (var d = from.getDepth(); d > 0; d--) if (from.node(d).getType() == LIST_ITEM) return false;
        return true;
    }

    static boolean verbatim(Node n) {
        return Boolean.TRUE.equals(n.getAttrs().get("verbatim"));
    }
}
