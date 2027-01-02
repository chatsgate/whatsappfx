package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The letters an avatar without a picture shows. */
class InitialsTest {
    @Test
    void firstLettersOfTheFirstTwoWords() {
        assertEquals("CB", Avatar.initials("~Corner Bakery"));
        assertEquals("MO", Avatar.initials("Meera (Office)"));
        assertEquals("T", Avatar.initials("trip"));
        assertEquals("", Avatar.initials("+1 555 010 0000"));
        assertEquals("", Avatar.initials(null));
    }
}
