package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.model.WaMessage;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

import static datapotter.arcadedbhelper.Query.query;

/** Asking the phone for the messages before one that is held here. Whose message that one is, is looked up when the caller does not say. */
final class OlderHistory {

    private OlderHistory() {}

    static Map<String, Object> request(Hub hub, String chat, JsonObject b) {
        var id = Json.str(b, "id");
        return of(chat, b, id == null ? null : query(hub.index.db(), WaMessage.TYPEDEF).eq(WaMessage.$key, WaMessage.keyOf(hub.account, chat, id)).firstOrNull());
    }

    static Map<String, Object> of(String chat, JsonObject b, WaMessage held) {
        var out = new LinkedHashMap<String, Object>();
        out.put("chat", chat);
        out.put("id", Json.str(b, "id"));
        var sender = Json.str(b, "sender") != null ? Json.str(b, "sender") : held == null ? null : held.sender();
        if (sender != null) out.put("sender", sender);
        var mine = Json.bool(b, "fromMe") != null ? Json.bool(b, "fromMe") : held == null ? null : held.fromMe();
        out.put("fromMe", Boolean.TRUE.equals(mine));
        var ts = Json.num(b, "ts") != null ? Json.num(b, "ts") : held == null ? null : held.ts();
        out.put("ts", ts == null ? 0L : ts);
        var count = Json.num(b, "count");
        out.put("count", count == null ? 50L : count);
        return out;
    }
}
