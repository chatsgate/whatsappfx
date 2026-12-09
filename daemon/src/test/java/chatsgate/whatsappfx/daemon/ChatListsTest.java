package chatsgate.whatsappfx.daemon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Set;

import static chatsgate.whatsappfx.daemon.ChatStatesTest.json;
import static org.junit.jupiter.api.Assertions.*;

class ChatListsTest {

    @Test
    void listsAndTheirChatsSurviveARestart(@TempDir Path dir) {
        var file = dir.resolve("lists.json");
        var lists = new ChatLists(file);
        lists.apply("listchat", json("{'id':'5','jid':'15550123456@s.whatsapp.net','alt':'999@lid','on':true}"));
        lists.apply("list", json("{'id':'5','name':'Work','type':'CUSTOM','order':2,'deleted':false}"));
        lists.apply("list", json("{'id':'1','name':'Unread','type':'UNREAD','order':0}"));
        lists.apply("favorites", json("{'jids':['999@lid']}"));

        var all = new ChatLists(file).all();
        assertEquals(java.util.List.of("Favourites", "Work"), all.stream().map(ChatLists.Entry::name).toList());
        assertFalse(all.getFirst().editable());
        assertEquals(Set.of("15550123456@s.whatsapp.net", "999@lid"), all.getLast().chats());

        lists.apply("listchat", json("{'id':'5','jid':'999@lid','on':false}"));
        assertEquals(Set.of("15550123456@s.whatsapp.net"), lists.all().getLast().chats());
        lists.apply("list", json("{'id':'5','deleted':true}"));
        assertEquals(1, lists.all().size());
    }
}
