package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaContact;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.arcadedb.database.DatabaseFactory;
import datapotter.arcadedbhelper.InitDoc;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static chatsgate.whatsappfx.daemon.ChatStatesTest.PN;
import static chatsgate.whatsappfx.daemon.ChatStatesTest.json;
import static org.junit.jupiter.api.Assertions.*;

class ChatVerbsTest {

    @Test
    void aChangeNeedsTheSendApprovalForThatChat() {
        var need = ChatVerbs.change(json("{'chat':'" + PN + "'}"));
        assertEquals(Tier.SEND, need.tier());
        assertEquals(PN, need.chat());
        assertThrows(IllegalArgumentException.class, () -> ChatVerbs.change(json("{}")));
        assertThrows(IllegalArgumentException.class, () -> ChatVerbs.flag(json("{}"), "pinned"));
    }

    @Test
    void everyKindOfFavouritesIsViewOnly(@TempDir Path dir) {
        var lists = new ChatLists(dir.resolve("lists.json"));
        lists.apply("favorites", json("{'jids':[]}"));
        lists.apply("list", json("{'id':'1','name':'Favorites','type':'PREDEFINED'}"));
        lists.apply("list", json("{'id':'2','name':'Preferred','type':'FAVORITES'}"));
        lists.apply("list", json("{'id':'3','name':'Work','type':'CUSTOM'}"));
        for (var id : List.of(ChatLists.FAVORITES, "1", "2")) {
            var refused = assertThrows(IllegalArgumentException.class, () -> ChatVerbs.find(lists.all(), id));
            assertTrue(refused.getMessage().contains("on the phone"), refused.getMessage());
        }
        assertEquals("3", ChatVerbs.find(lists.all(), "Work").id());
    }

    @Test
    void stateAndLabelsAsTheCommandLineSeesThem(@TempDir Path dir) {
        var lists = new ChatLists(dir.resolve("lists.json"));
        lists.apply("list", json("{'id':'5','name':'Work','type':'CUSTOM'}"));
        lists.apply("listchat", json("{'id':'5','jid':'" + PN + "','on':true}"));
        lists.apply("favorites", json("{'jids':[]}"));
        assertEquals("5", ChatVerbs.find(lists.all(), "work").id());
        assertEquals("5", ChatVerbs.find(lists.all(), "5").id());
        assertThrows(IllegalArgumentException.class, () -> ChatVerbs.find(lists.all(), "nothing"));
        assertThrows(IllegalArgumentException.class, () -> ChatVerbs.find(lists.all(), ChatLists.FAVORITES));
        try (var factory = new DatabaseFactory(dir.resolve("db").toString()); var db = factory.create()) {
            InitDoc.initDocTypes(db, WaMessage.TYPEDEF, WaChat.TYPEDEF, WaContact.TYPEDEF);
            assertEquals(false, ChatVerbs.state(db, "a", lists.all(), PN).get("known"));
            ChatStates.apply(db, "a", json("{'jid':'" + PN + "','pinned':55,'archived':true,'read':false}"));
            var s = ChatVerbs.state(db, "a", lists.all(), PN);
            assertEquals(true, s.get("pinned"));
            assertEquals(true, s.get("archived"));
            assertEquals(true, s.get("markedUnread"));
            assertEquals(List.of("Work"), s.get("labels"));
        }
    }
}
