package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Search;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** A list row answers to both addresses of its person, and shows a hidden id as no number. */
class OneRowTest {

    static final String PN = "15550100001@s.whatsapp.net", LID = "900000000001@lid";

    @Test
    void theRowIsTheChatByEitherAddress() {
        var row = new ChatRow(LID, "Asha", "15550100001", false, 5, 0);
        assertFalse(row.is(PN));
        row.jids = List.of(LID, PN);
        assertTrue(row.is(PN) && row.is(LID));
        assertFalse(row.is(null) || row.is("15550100002@s.whatsapp.net"));
        assertTrue(row.matches(Search.of("15550100001@s")) && row.matches(Search.of("900000000001")));
    }

    @Test
    void aHiddenIdIsNotAPhoneNumber() {
        assertEquals("Unknown number", ChatData.label(null, null, LID, false));
        assertEquals("+15550100001", ChatData.label(null, PN, LID, false));
        assertEquals("+15550100001", ChatData.label(null, null, PN, false));
        assertEquals("Unknown number", People.number("900000000777@lid"));
        assertEquals("+15550100001", People.number("15550100001:3@s.whatsapp.net"));
    }
}
