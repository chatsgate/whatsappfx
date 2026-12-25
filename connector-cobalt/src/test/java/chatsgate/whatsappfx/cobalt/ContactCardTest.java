package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.linked.contact.ContactCard;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Contact cards are read and written with the libraries the app ships (pom.xml leaves some of Cobalt's out). */
class ContactCardTest {
    @Test
    void aCardIsReadAndWritten() {
        var text = "BEGIN:VCARD\nVERSION:3.0\nN:;Dev;;;\nFN:Dev\nTEL;type=CELL;waid=15550100002:+1 555-010-0002\nEND:VCARD";
        var card = ContactCard.of(text);
        assertInstanceOf(ContactCard.Parsed.class, card, "parsed, not only kept as text");
        assertTrue(card.toString().contains("15550100002"), card.toString());
        assertTrue(ContactCard.of("Dev", Jid.of("15550100002@s.whatsapp.net")).toVcard().contains("BEGIN:VCARD"));
    }
}
