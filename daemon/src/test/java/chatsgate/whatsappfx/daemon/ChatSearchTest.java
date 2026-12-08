package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.model.WaMessage;
import com.arcadedb.database.DatabaseFactory;
import datapotter.arcadedbhelper.InitDoc;
import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaContact;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A LID chat is found by its phone number when only its messages carry it. */
class ChatSearchTest {

    @Test
    void numberOfALidChatComesFromItsMessages(@TempDir Path dir) {
        try (var factory = new DatabaseFactory(dir.resolve("db").toString()); var db = factory.create()) {
            InitDoc.initDocTypes(db, WaMessage.TYPEDEF, WaChat.TYPEDEF, WaContact.TYPEDEF);
            db.transaction(() -> db.newVertex("WaMessage").set("key", "a|9000000001@lid|1").set("account", "a")
                    .set("chat", "9000000001@lid").set("chatPn", "15550123456@s.whatsapp.net").set("ts", 5L).save());
            for (var q : new String[]{"+1 555 012 3456", "0123456", "555-012"})
                assertEquals(List.of("9000000001@lid"), jids(Queries.chats(db, "a", q, 10)), q);
            assertEquals(List.of(), jids(Queries.chats(db, "a", "777 777", 10)));
        }
    }

    static List<Object> jids(List<Map<String, Object>> rows) {
        return rows.stream().map(r -> r.get("jid")).toList();
    }
}
