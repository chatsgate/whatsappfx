package chatsgate.whatsappfx.daemon;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.Scratch.*;
import static org.junit.jupiter.api.Assertions.*;

/** Which addresses are one person, and above all which are not. */
class PairsTest {

    @Test
    void joinedOnlyOnceBothHoldSomethingAndThePairIsKnown() {
        var s = new Scratch();
        s.text(PN, null, "a", false, T, "old");
        assertEquals(List.of(PN), Pairs.chat(s.db, s.account, PN));
        s.text(LID, null, "b", false, T + 10, "new, number not known");
        assertEquals(2, s.chats().size(), "nobody said they are one");
        s.chat("{'jid':'" + LID + "','pn':'" + PN + "'}");
        for (var j : List.of(PN, LID)) assertEquals(List.of(LID, PN), Pairs.chat(s.db, s.account, j));
        assertEquals(1, s.chats().size(), "joined as soon as the number is learnt");
    }

    @Test
    void anAddressNothingIsStoredUnderStandsForTheOther() {
        var s = new Scratch();
        s.text(LID, PN, "a", false, T, "hello");
        assertEquals(List.of(LID), Pairs.chat(s.db, s.account, PN));
        assertEquals(List.of(PN, LID), Pairs.both(s.db, s.account, PN));
        assertNull(s.only().get("also"));
        assertEquals(List.of(RAVI), Pairs.chat(s.db, s.account, RAVI));
    }

    @Test
    void aSendersNumberInAGroupIsAPairToo() {
        var s = new Scratch();
        s.text(PN, null, "a", false, T, "old");
        s.text(LID, null, "b", false, T + 1, "new");
        var m = Scratch.json("{'chat':'" + GROUP + "','id':'g','sender':'900000000001:7@lid','senderPn':'" + PN + "','ts':" + T + ",'isGroup':true}");
        s.ingest.message(m);
        assertEquals(List.of(LID, PN), Pairs.chat(s.db, s.account, PN));
        assertEquals(List.of(GROUP), Pairs.chat(s.db, s.account, GROUP));
    }

    @Test
    void aNumberThatTwoPeopleHadIsJoinedWithNeither() {
        var s = new Scratch();
        s.text(PN, null, "a", false, T, "from whoever had the number then");
        s.text(LID, PN, "b", false, T + 10, "Asha");
        s.text(RAVI_LID, PN, "c", false, T + 20, "Ravi, who has it now");
        assertEquals(3, s.chats().size());
        for (var j : List.of(PN, LID, RAVI_LID)) assertEquals(List.of(j), Pairs.chat(s.db, s.account, j));
        // Asha's new number does not make the old one Ravi's
        s.text(LID, "15550100003@s.whatsapp.net", "d", false, T + 30, "my new number");
        assertEquals(List.of(PN), Pairs.chat(s.db, s.account, PN));
        assertEquals("15550100003@s.whatsapp.net", Pairs.number(s.db, s.account, LID));
    }

    @Test
    void aCallNamesItsCallersNumberNotTheChats() {
        var s = new Scratch();
        var me = "15550100009@s.whatsapp.net";
        s.text(me, null, "n", true, T, "note to self");
        // a placed call filed in the called person's chat, with the caller's own number beside it
        s.ingest.message(Scratch.json("{'chat':'" + LID + "','id':'call-1-offer','type':'call','sender':'900000000009@lid','senderPn':'" + me + "','chatPn':'" + me + "','fromMe':true,'ts':" + T + "}"));
        assertEquals(List.of(me), Pairs.chat(s.db, s.account, me));
        assertEquals(2, s.chats().size());
        // an incoming one is the caller's chat
        s.ingest.message(Scratch.json("{'chat':'" + RAVI_LID + "','id':'call-2-offer','type':'call','sender':'" + RAVI_LID + "','chatPn':'" + RAVI + "','ts':" + T + "}"));
        assertEquals(RAVI, Pairs.number(s.db, s.account, RAVI_LID));
    }

    @Test
    void eachLinkedNumberKnowsItsOwnPairs() {
        var one = new Scratch();
        var two = new Scratch();
        one.text(LID, PN, "a", false, T, "x");
        two.text(LID, null, "a", false, T, "x");
        assertEquals(PN, Pairs.number(one.db, one.account, LID));
        assertNull(Pairs.number(two.db, two.account, LID));
    }

    @Test
    void theSamePairsAreReadBackFromTheIndex() {
        var s = new Scratch();
        s.text(PN, null, "a", false, T, "x");
        s.text(LID, PN, "b", false, T + 5, "y");
        s.text(LID, null, "gone", false, T + 6, "z");
        s.only();
        s.db.transaction(() -> s.db.command("sql", "delete from WaMessage where account = '" + s.account + "' and msgId = 'gone'")); // forgets what is in memory
        assertEquals(List.of(LID, PN), Pairs.chat(s.db, s.account, PN));
        assertEquals(2L, s.only().get("messages"));
    }

    @Test
    void whatIsAPersonsAddress() {
        assertEquals("123@lid", Pairs.person("123:4@lid"));
        assertEquals("15550100001@s.whatsapp.net", Pairs.person("15550100001:12@s.whatsapp.net"));
        for (var no : new String[]{null, "", "@lid", ":1@lid", "status@broadcast", GROUP, "12x@lid", "1203@newsletter"}) assertNull(Pairs.person(no), no);
    }
}
