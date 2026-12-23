package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.daemon.forward.Items;
import chatsgate.whatsappfx.daemon.timeline.Timeline;
import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.Scratch.*;
import static org.junit.jupiter.api.Assertions.*;

/** A person's two addresses listed, read and marked as one chat. */
class OneChatTest {

    @Test
    void oneRowWithEverythingOfBoth() {
        var s = new Scratch();
        s.chat("{'jid':'" + PN + "','archived':true,'pinned':55,'unreadCount':2,'markedUnread':false,'muteEndTime':-1,'labels':'Work, Family'}");
        s.text(PN, null, "a", false, T, "old");
        s.text(LID, PN, "b", false, T + 10, "new");
        s.db.transaction(() -> { });
        s.chat("{'jid':'" + LID + "','labels':'Family, Bills'}");
        ChatStates.arrived(s.db, s.account, LID);
        var r = s.only();
        assertEquals(LID, r.get("jid"));
        assertEquals(PN, r.get("also"));
        assertEquals(PN, r.get("pn"));
        assertEquals(T + 10, r.get("lastMsgTs"));
        assertEquals(3L, r.get("unread"));
        assertEquals(55L, r.get("pinned"));
        assertEquals(true, r.get("archived"));
        assertEquals("Family, Bills, Work", r.get("labels"));
        assertEquals(2L, r.get("messages"));
        assertEquals(-1L, Mutes.end(s.db, s.account, LID), "muted before the second address came");
        assertEquals(1, ChatStates.pins(s.db, s.account));
        for (var q : List.of("0100001", "900000000001", "bills")) assertEquals(1, Queries.chats(s.db, s.account, q, 10).size(), q);
        // read, or changed on the phone: both
        ChatStates.seen(s.db, s.account, LID);
        assertEquals(0L, s.only().get("unread"));
        ChatStates.apply(s.db, s.account, json("{'jid':'" + LID + "','pinned':0,'archived':false,'read':false}"));
        r = s.only();
        assertEquals(List.of(0L, false, true), List.of(r.get("pinned"), r.get("archived"), r.get("markedUnread")));
        ChatStates.read(s.db, s.account, PN);
        assertEquals(false, s.only().get("markedUnread"));
    }

    @Test
    void readOnThePhoneUpToATimeLeavesWhatCameLater() {
        var s = new Scratch();
        s.text(PN, null, "a", false, T, "old");
        ChatStates.arrived(s.db, s.account, PN);
        s.text(LID, PN, "b", false, T + 10, "new");
        ChatStates.arrived(s.db, s.account, LID);
        ChatStates.apply(s.db, s.account, json("{'jid':'" + PN + "','alt':'" + LID + "','read':true,'ts':" + (T + 5) + "}"));
        assertEquals(1L, s.only().get("unread"));
    }

    @Test
    void messagesOfBothInTimeOrderByEitherAddress() {
        var s = new Scratch();
        s.text(PN, null, "p1", false, T, "one apple");
        s.text(LID, PN, "l1", false, T + 10, "two");
        s.text(PN, null, "p2", true, T + 20, "three apples");
        s.text(LID, PN, "l2", true, T + 30, "four");
        s.text(RAVI, null, "r", false, T + 15, "someone else's apple");
        for (var j : List.of(PN, LID)) {
            assertEquals(List.of("l2", "p2", "l1", "p1"), ids(s.shown(j)));
            assertEquals(List.of("p2", "p1"), ids(Queries.messages(s.db, s.account, j, "APPLE", null, 10)));
        }
        var lines = Timeline.lines(s.db, s.journal, s.account, LID, s.shown(LID));
        assertEquals(4, lines.size());
        assertEquals("three apples", lines.get("p2").get("text").getAsString(), "from the journal of its own address");
    }

    @Test
    void pagesAcrossBothMissAndRepeatNothingWhenTimesAreEqual() {
        var s = new Scratch();
        var all = new HashSet<Object>();
        for (var i = 0; i < 60; i++) {
            var lid = i % 3 != 0;
            // seven messages to a second, under both addresses
            s.text(lid ? LID : PN, lid ? PN : null, "m" + i, false, T + i / 7, "n" + i);
            all.add("m" + i);
        }
        for (var limit : new int[]{1, 5, 7, 10, 100}) {
            var seen = new ArrayList<Object>();
            var last = Long.MAX_VALUE;
            for (Long before = null; ; before = last) {
                var page = Queries.page(s.db, s.account, LID, before, limit);
                if (page.isEmpty()) break;
                assertTrue(page.size() >= Math.min(limit, 60 - seen.size()) && page.size() <= limit + 7, "page of " + page.size());
                for (var r : page) {
                    var ts = (Long) r.get("ts");
                    assertTrue(ts <= last);
                    last = ts;
                }
                seen.addAll(ids(page));
            }
            assertEquals(60, seen.size(), "limit " + limit);
            assertEquals(all, new HashSet<>(seen));
        }
        assertEquals(10, Queries.messages(s.db, s.account, LID, null, null, 10).size(), "the command line's limit is exact");
    }

    @Test
    void aMessageStoredUnderBothIsShownOnceWithTheFileOfEither() {
        var s = new Scratch();
        var image = "{\"imageMessage\":{\"mimetype\":\"image/jpeg\"}}";
        s.message(PN, null, "x", false, T, "text", "", image);
        s.filed(PN, "x", "C:/pictures/x.jpg");
        s.message(LID, PN, "x", false, T, "text", "", image);
        s.text(LID, PN, "y", false, T + 1, "after");
        var v = s.shown(LID);
        assertEquals(List.of("y", "x"), ids(v));
        assertEquals(List.of(LID, "done", "C:/pictures/x.jpg"), List.of(v.getLast().get("chat"), v.getLast().get("mediaState"), v.getLast().get("localPath")));
        assertEquals(1, Queries.media(s.db, s.account, PN, null, 10).size());
    }

    @Test
    void aReactionTakenBackUnderTheOtherAddressIsGone() {
        var s = new Scratch();
        s.text(PN, null, "m", true, T, "good news");
        s.react(PN, null, "r1", T + 1, "m", "👍");
        assertEquals(1, ((List<?>) s.shown(PN).getFirst().get("reactions")).size());
        s.react(LID, PN, "r2", T + 2, "m", "❤️");
        var one = (List<?>) s.shown(PN).getFirst().get("reactions");
        assertEquals("❤️", ((Map<?, ?>) one.getFirst()).get("emoji"));
        assertEquals(1, one.size(), "one person, one reaction");
        s.react(LID, PN, "r3", T + 3, "m", "");
        assertNull(s.shown(LID).getFirst().get("reactions"));
        s.message(LID, PN, "e", true, T + 4, "text", "", "{\"protocolMessage\":{\"key\":{\"ID\":\"m\"},\"type\":\"MESSAGE_EDIT\",\"editedMessage\":{\"conversation\":\"better news\"}}}");
        assertEquals("better news", s.shown(LID).getFirst().get("text"), "an edit sent to the other address");
        assertEquals(1, Timeline.messagesOf(s.db, s.journal, s.account, null, "news", null, 10, T + 99).size());
    }

    @Test
    void forwardReadsEachMessageFromItsOwnAddress() {
        var s = new Scratch();
        s.text(PN, null, "p", false, T, "older");
        s.text(LID, PN, "l", false, T + 1, "newer");
        var items = Items.read(s.db, s.journal, s.account, LID, List.of("l", "p", "none"), T + 99);
        assertEquals(List.of("p", "l", "none"), items.stream().map(i -> i.id()).toList());
        assertEquals(List.of(PN, LID), items.stream().limit(2).map(i -> i.chat()).toList());
        assertTrue(items.get(0).body().contains("older") && items.get(1).body().contains("newer"));
        assertNotNull(items.get(2).refused());
    }
}
