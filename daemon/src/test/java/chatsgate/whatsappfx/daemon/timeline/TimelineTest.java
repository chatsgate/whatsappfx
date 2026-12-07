package chatsgate.whatsappfx.daemon.timeline;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.timeline.Synthetic.*;
import static org.junit.jupiter.api.Assertions.*;

/** Reactions, edits and deletes from others, merged when the chat is read, over messages already in a scratch index. */
class TimelineTest {

    static final long T = 1_765_000_000L;

    @Test
    void reactionsSitOnTheirMessageOnePerPersonNotAsBubbles() {
        var s = new Synthetic();
        s.text(GROUP, "m1", false, ASHA, T, "Lunch at one?");
        s.text(GROUP, "m2", true, null, T + 10, "Yes");
        s.reaction(GROUP, "r1", false, ASHA, T + 20, "m2", "👍");
        s.reaction(GROUP, "r2", false, RAVI, T + 30, "m2", "😂");
        s.reaction(GROUP, "r3", false, ASHA, T + 40, "m2", "❤️");
        s.reaction(GROUP, "r4", false, RAVI, T + 50, "m2", "");
        s.reaction(GROUP, "r5", true, null, T + 60, "m1", "🙏");
        var v = s.view(GROUP, T + 100);
        assertEquals(List.of("m2", "m1"), v.stream().map(r -> r.get("id")).toList(), "no emoji rows left");
        @SuppressWarnings("unchecked") var on2 = (List<Map<String, Object>>) byId(v, "m2").get("reactions");
        assertEquals(1, on2.size(), "Ravi took his away");
        assertEquals("❤️", on2.getFirst().get("emoji"), "Asha's newer one replaced her older one");
        @SuppressWarnings("unchecked") var on1 = (List<Map<String, Object>>) byId(v, "m1").get("reactions");
        assertEquals(true, on1.getFirst().get("fromMe"));
    }

    @Test
    void aReceivedEditReplacesTheTextAndIsMarked() {
        var s = new Synthetic();
        s.text(ASHA, "e1", false, ASHA, T, "See you at nine");
        s.edit(ASHA, "e2", false, ASHA, T + 30, "e1", "See you at ten", false);
        s.text(ASHA, "e3", true, null, T + 40, "Fine");
        s.edit(ASHA, "e4", true, null, T + 50, "e3", "Fine, at ten", true);
        var v = s.view(ASHA, T + 100);
        assertEquals(List.of("e3", "e1"), v.stream().map(r -> r.get("id")).toList());
        assertEquals("See you at ten", byId(v, "e1").get("text"));
        assertEquals(true, byId(v, "e1").get("edited"));
        assertEquals(T, byId(v, "e1").get("ts"), "an edited message keeps its place");
        assertEquals("Fine, at ten", byId(v, "e3").get("text"), "our own edit, as BuildEdit wraps it");
    }

    @Test
    void onlyTheAuthorEditsInAGroup() {
        var s = new Synthetic();
        s.text(GROUP, "g1", false, ASHA, T, "Bring the maps");
        s.edit(GROUP, "g2", false, RAVI, T + 5, "g1", "Bring nothing", false);
        var v = s.view(GROUP, T + 100);
        assertEquals("Bring the maps", byId(v, "g1").get("text"));
        assertNull(byId(v, "g1").get("edited"));
    }

    @Test
    void deletedForEveryoneDropsTheContentFromViewNotFromTheJournal() throws Exception {
        var s = new Synthetic();
        s.text(ASHA, "d1", false, ASHA, T, "a secret");
        s.reaction(ASHA, "d2", true, null, T + 5, "d1", "😮");
        s.revoke(ASHA, "d3", false, ASHA, T + 10, "d1");
        s.text(ASHA, "d4", true, null, T + 20, "mine to delete");
        s.revoke(ASHA, "d5", true, null, T + 30, "d4");
        var v = s.view(ASHA, T + 100);
        assertEquals(List.of("d4", "d1"), v.stream().map(r -> r.get("id")).toList());
        var d1 = byId(v, "d1");
        assertEquals(true, d1.get("deleted"));
        assertNull(d1.get("text"));
        assertNull(d1.get("reactions"), "a deleted message keeps no reactions");
        assertEquals("sender", d1.get("deletedBy"));
        assertEquals("me", byId(v, "d4").get("deletedBy"));
        assertTrue(Files.readString(s.journal.fileFor(ASHA)).contains("a secret"), "the journal keeps everything");
        assertTrue(Timeline.messagesOf(s.db, s.journal, s.account, null, "secret", null, 50, T + 100).isEmpty(), "a search finds no deleted text");
    }

    @Test
    void aGroupAdminMayDeleteSomeoneElsesMessage() {
        var s = new Synthetic();
        s.text(GROUP, "a1", false, ASHA, T, "spam");
        s.revoke(GROUP, "a2", false, RAVI, T + 10, "a1");
        assertEquals("admin", byId(s.view(GROUP, T + 100), "a1").get("deletedBy"));
    }

    @Test
    void aFullPageStaysFullWhenOpsFoldAway() {
        var s = new Synthetic();
        for (var i = 0; i < 30; i++) {
            s.text(RAVI, "p" + i, false, RAVI, T + i * 10, "message " + i);
            s.reaction(RAVI, "q" + i, true, null, T + i * 10 + 1, "p" + i, "👍");
        }
        var page = Timeline.messagesOf(s.db, s.journal, s.account, RAVI, null, null, 20, T + 1000);
        assertEquals(20, page.size());
        assertEquals("p29", page.getFirst().get("id"));
        assertTrue(page.stream().allMatch(r -> r.get("reactions") != null));
    }
}
