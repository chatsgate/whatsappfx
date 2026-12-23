package chatsgate.whatsappfx.daemon;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.Scratch.*;
import static org.junit.jupiter.api.Assertions.*;

/** The one name of a person, and never a hidden id in its place. */
class OneNameTest {

    @Test
    void aSavedNameWinsOverAStoredOwnName() {
        var s = new Scratch();
        s.chat("{'jid':'" + LID + "','pn':'" + PN + "','name':'ash'}");
        s.text(LID, PN, "a", false, T, "hi");
        assertEquals("ash", s.only().get("name"), "as stored, while nothing says whose word it is");
        s.contact(PN, null, "ash");
        assertEquals("~ash", s.only().get("name"));
        assertEquals("+15550100001", Called.forCall(s.db, s.account, LID), "a call has the saved name or the number");
        s.contact(PN, "Asha Rao", "ash");
        assertEquals("Asha Rao", s.only().get("name"));
        for (var j : List.of(LID, PN)) assertEquals("Asha Rao", Called.forCall(s.db, s.account, j));
    }

    @Test
    void aHiddenIdIsNeverShownAsANumber() {
        var s = new Scratch();
        assertEquals(Called.UNKNOWN, Called.forCall(s.db, s.account, LID));
        assertEquals("+15550100002", Called.forCall(s.db, s.account, RAVI));
        assertEquals(Called.UNKNOWN, Called.sender(s.db, s.account, json("{'chat':'" + LID + "','sender':'" + LID + "'}")));
        assertEquals("~ash", Called.sender(s.db, s.account, json("{'chat':'" + LID + "','sender':'" + LID + "','pushName':'ash'}")));
        s.ingest.message(json("{'chat':'" + LID + "','id':'a','sender':'" + LID + "','pushName':'ash','ts':" + T + "}"));
        assertEquals("~ash", s.only().get("name"), "no number and no contact: what their messages call them");
        s.text(LID, PN, "b", false, T, "now with a number");
        assertNull(s.only().get("name"), "the list shows the number");
        assertEquals("+15550100001", Called.sender(s.db, s.account, json("{'chat':'" + LID + "','sender':'900000000001:3@lid'}")));
    }

    @Test
    void anOwnNameIsStoredWithItsTilde() {
        assertEquals("~ash", Names.storable(json("{'name':'ash','pushName':'ash','fullName':'','businessName':''}")));
        assertEquals("Asha Rao", Names.storable(json("{'name':'Asha Rao','pushName':'ash','fullName':'Asha Rao'}")));
        assertEquals("ash", Names.storable(json("{'name':'ash','pushName':'ash','fullName':'ash'}")), "saved under the same word");
        assertEquals("Book club", Names.storable(json("{'name':'Book club'}")));
        assertNull(Names.storable(json("{'jid':'" + PN + "','pn':'" + PN + "'}")));
    }

    @Test
    void onlyChangedContactsAreWritten() {
        var s = new Scratch();
        var rows = List.of(json("{'jid':'" + PN + "','fullName':'Asha Rao','pushName':'ash','businessName':''}"), json("{'jid':'" + RAVI + "','pushName':'ravi'}"));
        assertEquals(2, Names.store(s.db, s.account, s.ingest, rows));
        assertEquals(0, Names.store(s.db, s.account, s.ingest, rows));
        assertEquals(1, Names.store(s.db, s.account, s.ingest, List.of(rows.getFirst(), json("{'jid':'" + RAVI + "','fullName':'Ravi','pushName':'ravi'}"))));
    }
}
