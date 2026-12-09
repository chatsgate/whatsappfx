package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.Slice.Piece.*;
import static org.junit.jupiter.api.Assertions.*;

class SliceTest {

    static final List<Slice.Piece> LINE = List.of(words("hello "), words("big"), words(" world"), room("    10:42 "));

    @Test
    void partOfOneRunAndAcrossRuns() {
        assertEquals("ell", Slice.of(LINE, 1, 4));
        assertEquals("lo big w", Slice.of(LINE, 3, 11));
        assertEquals("hello big world", Slice.of(LINE, 0, 99));
    }

    @Test
    void theTimesRoomIsNeverCopied() {
        assertEquals(15, Slice.end(LINE));
        assertEquals(" world", Slice.of(LINE, 9, 30));
    }

    @Test
    void inlineCodeComesWholeOrNotAtAll() {
        var line = List.of(words("run "), unit("git status"), words(" now"));
        assertEquals("run git status now", Slice.of(line, 0, 99));
        assertEquals("un ", Slice.of(line, 1, 4));
        assertEquals("git status", Slice.of(line, 4, 5));
    }

    @Test
    void severalLinesKeepTheirBreaks() {
        var lines = List.of(List.of(words("one two")), List.of(words("- "), words("three")), List.of(words("four")));
        assertEquals("two\n- three\nfou", Slice.of(lines, 0, 4, 2, 3));
        // dragged upward gives the same words
        assertEquals("two\n- three\nfou", Slice.of(lines, 2, 3, 0, 4));
    }

    @Test
    void aBreakInsideAFlowIsNotDoubled() {
        var lines = List.of(List.of(words("a"), words("\n"), words("b")), List.of(words("c")));
        assertEquals("a\nb\nc", Slice.of(lines, 0, 0, 1, 1));
    }
}
