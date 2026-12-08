package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.arcadedb.database.DatabaseFactory;
import com.google.gson.JsonParser;
import datapotter.arcadedbhelper.InitDoc;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatStatesTest {

    static final String PN = "15550123456@s.whatsapp.net", LID = "999000111@lid";

    @Test
    void phoneChangesReachTheChatTheIndexHolds(@TempDir Path dir) {
        try (var factory = new DatabaseFactory(dir.resolve("db").toString()); var db = factory.create()) {
            InitDoc.initDocTypes(db, WaMessage.TYPEDEF, WaChat.TYPEDEF);
            db.transaction(() -> db.newVertex("WaMessage").set("key", "a|" + LID + "|1").set("account", "a").set("chat", LID).set("ts", 100L).set("fromMe", false).save());

            assertEquals(List.of(LID), ChatStates.apply(db, "a", json("{'jid':'" + PN + "','alt':'" + LID + "','pinned':55}")));
            assertEquals(55L, ChatStates.find(db, "a", LID).pinned());
            assertEquals(1, ChatStates.pins(db, "a"));

            ChatStates.arrived(db, "a", LID);
            ChatStates.arrived(db, "a", LID);
            assertEquals(2L, ChatStates.find(db, "a", LID).unreadCount());

            // read on the phone only up to before the newest message: still waiting
            ChatStates.apply(db, "a", json("{'jid':'" + LID + "','read':true,'ts':50}"));
            assertEquals(2L, ChatStates.find(db, "a", LID).unreadCount());
            ChatStates.apply(db, "a", json("{'jid':'" + LID + "','read':true,'ts':100}"));
            assertEquals(0L, ChatStates.find(db, "a", LID).unreadCount());

            ChatStates.apply(db, "a", json("{'jid':'" + LID + "','read':false,'ts':100}"));
            assertTrue(ChatStates.find(db, "a", LID).markedUnread());
            ChatStates.apply(db, "a", json("{'jid':'" + LID + "','archived':true}"));
            assertTrue(ChatStates.find(db, "a", LID).archived());
            // older history for one chat must leave its state alone
            new chatsgate.whatsappfx.core.Ingest("a", null, db).chat(json("{'jid':'" + LID + "','endOfHistory':false}"));
            assertTrue(ChatStates.find(db, "a", LID).archived());
            assertEquals(55L, ChatStates.find(db, "a", LID).pinned());
        }
    }

    static com.google.gson.JsonObject json(String s) {
        return JsonParser.parseString(s.replace('\'', '"')).getAsJsonObject();
    }
}
