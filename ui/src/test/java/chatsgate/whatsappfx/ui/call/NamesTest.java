package chatsgate.whatsappfx.ui.call;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NamesTest {

    @Test void emojiAfterTheNameAreLeftOut() {
        assertEquals("~ Dr.Rao", Names.plain("~ Dr.Rao😇🕉️💪🦴🐾🐾"));
    }

    @Test void joinedAndSkinToneEmojiGoToo() {
        assertEquals("Asha K", Names.plain("Asha 👩🏽‍⚕️ K"));
    }

    @Test void plainNamesAndOtherScriptsStayAsTheyAre() {
        assertEquals("Asha", Names.plain("Asha"));
        assertEquals("राम कुमार", Names.plain("राम कुमार"));
        assertEquals("A‌b", Names.plain("A‌b"));
    }

    @Test void aNameOfOnlyEmojiReadsContact() {
        assertEquals("Contact", Names.plain("😇🐾"));
        assertEquals("Contact", Names.plain(null));
        assertEquals("Contact", Names.plain("~ 😇"));
    }
}
