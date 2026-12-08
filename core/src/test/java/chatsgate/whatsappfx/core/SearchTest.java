package chatsgate.whatsappfx.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SearchTest {

    static final String PHONE = "15550123456";

    @Test
    void numbersHoweverWritten() {
        for (var q : new String[]{"15550123456", "+15550123456", "+1 555 012 3456", "+1 (555) 012-3456", "00 1 555 012 3456",
                "0555 012 3456", "012 3456", "123456", "0123456", "5550123456", "555-012", "+1.555.012", "‪+1 555 012 3456‬",
                "+1 555‑012"})
            assertTrue(Search.of(q).number(PHONE), q);
        for (var q : new String[]{"999999", "+2 555 012", "abc", "555 a", "+", " - ", ""})
            assertFalse(Search.of(q).number(PHONE), q);
        assertFalse(Search.of("123456").number(null));
    }

    @Test
    void namesWithoutAccentsOrCase() {
        assertTrue(Search.of("jose").text(Search.fold("José Núñez")));
        assertTrue(Search.of("NÚNEZ").text(Search.fold("Jose Nunez")));
        assertTrue(Search.of("zoe").text(Search.fold("Zoë K")));
        assertFalse(Search.of("कम").text(Search.fold("काम")), "a Devanagari vowel sign is not an accent");
        assertTrue(Search.of("  ").empty());
    }
}
