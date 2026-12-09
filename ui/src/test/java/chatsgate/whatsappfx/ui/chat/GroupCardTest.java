package chatsgate.whatsappfx.ui.chat;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GroupCardTest {

    private static String outcome(String action, String who, String json) {
        return GroupCard.outcome(action, who, JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void anAddIsDoneOnlyWhenEveryPersonAnswersWithoutError() {
        assertEquals("Done: +15550100 was added.",
                outcome("add", "+15550100", "{\"results\":[{\"jid\":\"15550100@s.whatsapp.net\",\"error\":0}],\"notOnWhatsApp\":[]}"));
        assertEquals("Done: Sample was removed.",
                outcome("remove", "Sample", "{\"results\":[{\"jid\":\"15550100@s.whatsapp.net\",\"error\":0}]}"));
    }

    @Test
    void aRefusalIsSaidInPlainWordsAndNeverShownAsDone() {
        var invite = outcome("add", "+15550100", "{\"results\":[{\"jid\":\"x@s.whatsapp.net\",\"error\":403}]}");
        assertTrue(invite.startsWith("Not done."), invite);
        assertTrue(invite.contains("invitation"), invite);
        assertTrue(outcome("add", "+15550100", "{\"results\":[{\"error\":409}]}").contains("already in the group"));
        var unknown = outcome("add", "+15550100", "{\"results\":[],\"notOnWhatsApp\":[\"+15550100\"]}");
        assertTrue(unknown.startsWith("Not done.") && unknown.contains("not on WhatsApp"), unknown);
    }

    @Test
    void aMemberRowShowsNameNumberAndRole() {
        assertEquals("Sample   +15550100   admin", new GroupCard.Member("a", "15550100", "Sample", true, false).shown());
        assertEquals("+15550100   (you)", new GroupCard.Member("a", "15550100", null, false, true).shown());
        assertEquals("Unknown member", new GroupCard.Member("a", null, null, false, false).shown());
    }
}
