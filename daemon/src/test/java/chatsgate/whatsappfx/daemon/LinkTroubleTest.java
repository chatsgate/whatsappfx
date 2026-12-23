package chatsgate.whatsappfx.daemon;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LinkTroubleTest {

    @Test
    void aPasskeyIsSaidUntilTheNumberIsLinked() {
        assertEquals(LinkTrouble.PASSKEY, LinkTrouble.after(null, "passkey", null));
        assertEquals(LinkTrouble.PASSKEY, LinkTrouble.after(LinkTrouble.PASSKEY, "disconnected", null));
        assertNull(LinkTrouble.after(LinkTrouble.PASSKEY, "pair", null));
    }

    @Test
    void outdatedAndRefusedAreSaidAndStayUntilConnected() {
        var outdated = LinkTrouble.after(null, "outdated", null);
        assertEquals(LinkTrouble.OUTDATED, outdated);
        assertEquals(outdated, LinkTrouble.after(outdated, "disconnected", null));
        assertNull(LinkTrouble.after(outdated, "connected", null));

        var data = new JsonObject();
        data.addProperty("reason", "503: service unavailable");
        var refused = LinkTrouble.after(null, "connectfailure", data);
        assertTrue(refused.contains("503: service unavailable"), refused);
        assertTrue(LinkTrouble.after(null, "connectfailure", null).contains("no reason given"));
    }
}
