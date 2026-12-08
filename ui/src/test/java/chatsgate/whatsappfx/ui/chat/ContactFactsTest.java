package chatsgate.whatsappfx.ui.chat;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContactFactsTest {

    @Test
    void onlyWhatIsKnownIsListed() {
        var info = new JsonObject();
        info.addProperty("pushName", "Sample Person");
        info.addProperty("fullName", "");
        info.addProperty("about", "Available");
        var facts = ContactFacts.of("15550100", null, info);
        assertEquals(List.of("Phone", "Their own name", "About"), List.copyOf(facts.keySet()));
        assertEquals("+15550100", facts.get("Phone"));
        assertEquals("Sample\nPhone: +15550100\nTheir own name: Sample Person\nAbout: Available", ContactFacts.text("Sample", facts));
    }

    @Test
    void aHiddenNumberSaysSo() {
        assertEquals("not shared with you", ContactFacts.of(null, null, null).get("Phone"));
        assertEquals("123@lid", ContactCard.person("123:4@lid"));
    }
}
