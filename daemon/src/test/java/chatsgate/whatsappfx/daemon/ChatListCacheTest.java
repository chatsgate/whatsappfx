package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaContact;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.arcadedb.database.Database;
import com.arcadedb.database.DatabaseFactory;
import datapotter.arcadedbhelper.InitDoc;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatListCacheTest {

    static final String CHAT = "15550123456@s.whatsapp.net";

    @Test
    void laterWritesReachTheListAndPagesStayNewestFirst(@TempDir Path dir) {
        try (var factory = new DatabaseFactory(dir.resolve("db").toString()); var db = factory.create()) {
            InitDoc.initDocTypes(db, WaMessage.TYPEDEF, WaChat.TYPEDEF, WaContact.TYPEDEF);
            db.command("sql", "create index if not exists on WaMessage (chat, ts) notunique");
            for (var ts : new long[]{30, 10, 50}) message(db, CHAT, ts);
            assertEquals(50L, Queries.chats(db, "a", null, 10).getFirst().get("lastMsgTs"));

            message(db, CHAT, 40);
            message(db, CHAT, 70);
            db.transaction(() -> db.newVertex("WaContact").set("key", "a|" + CHAT).set("account", "a").set("jid", CHAT).set("fullName", "Someone").save());
            var row = Queries.chats(db, "a", null, 10).getFirst();
            assertEquals(70L, row.get("lastMsgTs"));
            assertEquals(5L, row.get("messages"));
            assertEquals("Someone", row.get("name"));

            assertEquals(java.util.List.of(70L, 50L, 40L), Queries.messages(db, "a", CHAT, null, null, 3).stream().map(m -> m.get("ts")).toList());
            assertEquals(java.util.List.of(40L, 30L, 10L), Queries.messages(db, "a", CHAT, null, 50L, 5).stream().map(m -> m.get("ts")).toList());

            db.transaction(() -> db.command("sql", "delete from WaMessage where ts = 70"));
            assertEquals(50L, Queries.chats(db, "a", null, 10).getFirst().get("lastMsgTs"));
        }
    }

    static void message(Database db, String chat, long ts) {
        db.transaction(() -> db.newVertex("WaMessage").set("key", "a|" + chat + "|" + ts).set("account", "a").set("chat", chat).set("ts", ts).save());
    }
}
