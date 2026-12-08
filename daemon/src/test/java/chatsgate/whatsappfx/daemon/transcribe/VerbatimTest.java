package chatsgate.whatsappfx.daemon.transcribe;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

class VerbatimTest {

    @Test
    void theSameWordsAreClose() {
        assertTrue(Verbatim.close("the blue lantern is on the table", "The blue lantern is on the table."));
        assertTrue(Verbatim.close("i dont know where it is now", "I don't know where it is now"));
        assertTrue(Verbatim.close("please bring the red box to the station", "Please bring the red box to the Station"));
    }

    @Test
    void aRewriteIsNot() {
        assertFalse(Verbatim.close("he go to market yesterday", "He went to the market yesterday."));
        assertFalse(Verbatim.close("me not coming", "I am not coming."));
        assertFalse(Verbatim.close("yes", "Thank you for watching."));
        assertFalse(Verbatim.close("the blue lantern is on the table", "We will discuss the budget next week."));
    }

    @Test
    void emptyIsNeverClose() {
        assertFalse(Verbatim.close("", "hello"));
        assertFalse(Verbatim.close("hello", ""));
        assertFalse(Verbatim.close(null, null));
        assertFalse(Verbatim.close("...", "?"));
    }

    @Test
    void numbersAsDigitsOrWords() {
        assertTrue(Verbatim.close("i need twenty five chairs", "I need 25 chairs."));
        assertTrue(Verbatim.close("it costs three hundred", "It costs 300."));
        assertTrue(Verbatim.close("pay two thousand five hundred", "Pay 2,500"));
        assertTrue(Verbatim.close("code is nine eight seven six", "Code is 9876."));
        assertEquals(List.of("25"), Verbatim.words("twenty-five"));
        assertFalse(Verbatim.close("i need fifteen chairs", "I need 50 chairs."));
    }
}
