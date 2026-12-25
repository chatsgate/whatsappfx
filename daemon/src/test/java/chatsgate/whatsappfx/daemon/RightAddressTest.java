package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Connector;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.*;

import module java.base;

import static chatsgate.whatsappfx.daemon.Scratch.*;
import static org.junit.jupiter.api.Assertions.*;

/** What is done to a message goes to WhatsApp under the address it is stored under, whichever the chat was named by; and names come on connect. */
class RightAddressTest {

    static Hub hub;
    static Scratch s;

    @BeforeAll
    static void start() throws Exception {
        hub = new Hub(new Accounts(Config.load()), new AccountSpec("ra" + System.nanoTime(), "Test", "#336699"),
                (event, exit) -> new Connector(() -> new ProcessBuilder(FakeConnector.command()).start(), "ra", event, exit, 100));
        s = new Scratch(hub.account);
        s.text(PN, null, "p", true, T, "old");
        s.text(LID, PN, "l", true, T + 10, "new");
        hub.connector.start();
    }

    @AfterAll
    static void stop() { hub.connector.stop(); }

    static JsonObject args(Map<String, Object> r) { return ((JsonObject) r.get("result")).getAsJsonObject("args"); }

    @Test
    void everyActionFindsTheMessagesAddress() throws Exception {
        for (var named : List.of(PN, LID)) for (var m : Map.of("p", PN, "l", LID).entrySet()) {
            var id = m.getKey();
            var home = m.getValue();
            var done = List.of(Writes.react(hub, named, id, "👍", null, null), Writes.star(hub, named, id, true, null, null), Writes.edit(hub, named, id, "changed"),
                    Writes.delete(hub, named, id), Writes.reply(hub, named, id, "answer", null));
            for (var r : done) assertEquals(home, args(r).get("chat").getAsString(), named + " " + id + " " + r);
            assertEquals(id.equals("p") ? "old" : "new", args(done.getLast()).getAsJsonObject("quoteBody").get("conversation").getAsString());
        }
        assertEquals(LID, args(Writes.delete(hub, LID, "unknown")).get("chat").getAsString());
        var rows = Sql.all(s.db, "select chat, msgId, reaction from WaMessage where account = '" + s.account + "' and msgId in ['p', 'l']");
        assertEquals(2, rows.size(), "no row made under the wrong address");
        assertTrue(rows.stream().allMatch(r -> "👍".equals(r.get("reaction"))));
    }

    @Test
    void aPinHoldsForBothAndCanBeTakenOff() throws Exception {
        ChatStates.pin(hub, LID, true);
        for (var j : List.of(PN, LID)) assertTrue(ChatStates.find(s.db, s.account, j).pinned() > 0);
        ChatStates.pin(hub, PN, false);
        for (var j : List.of(PN, LID)) assertEquals(0L, ChatStates.find(s.db, s.account, j).pinned());
        ChatStates.mark(hub, PN, false);
        assertEquals(true, ChatVerbs.state(s.db, s.account, List.of(), LID).get("markedUnread"));
        ChatStates.mark(hub, LID, true);
        for (var j : List.of(PN, LID)) assertEquals(false, ChatVerbs.state(s.db, s.account, List.of(), j).get("markedUnread"));
    }

    @Test
    void aLabelPutOnUnderOneAddressComesOffUnderTheOther() throws Exception {
        hub.lists.apply("list", json("{'id':'5','name':'Work','type':'CUSTOM'}"));
        hub.lists.set(hub, "5", LID, true);
        assertEquals(List.of("Work"), ChatVerbs.state(s.db, s.account, hub.lists.all(), PN).get("labels"));
        hub.lists.set(hub, "5", PN, false);
        assertTrue(hub.lists.all().getFirst().chats().isEmpty());
    }

    @Test
    void contactsAreReadOnConnect() throws Exception {
        assertEquals("+15550100001", chatsgate.whatsappfx.daemon.call.CallOps.nameOf(hub, LID));
        var told = new CountDownLatch(1);
        hub.onChatState = c -> told.countDown();
        hub.connector.call("say", Map.of("line", "{\"event\":\"connected\",\"data\":{}}"), 10);
        assertTrue(told.await(20, TimeUnit.SECONDS));
        assertEquals("Asha Rao", hub.chat(LID).name());
        assertEquals("Asha Rao", chatsgate.whatsappfx.daemon.call.CallOps.nameOf(hub, LID));
    }
}
