package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;

import module java.base;

/** The command line's view of a chat as a whole (pinned, unread, archived, labels and lists), and its changes to it. */
final class ChatVerbs {

    private ChatVerbs() {}

    /** A change needs what a star or a reaction needs: the SEND approval for that one chat. */
    static Need change(JsonObject b) {
        return Need.change(require(b, "chat"), false);
    }

    static Map<String, Object> state(Database db, String account, List<ChatLists.Entry> lists, String chat) {
        var c = JoinedChats.one(db, account, chat);
        var jids = Pairs.both(db, account, chat);
        var m = new LinkedHashMap<String, Object>();
        m.put("chat", chat);
        m.put("known", c.get("known"));
        m.put("pinned", c.get("pinned") instanceof Long p && p > 0);
        m.put("unreadCount", c.get("unread") == null ? 0L : c.get("unread"));
        m.put("markedUnread", Boolean.TRUE.equals(c.get("markedUnread")));
        m.put("archived", Boolean.TRUE.equals(c.get("archived")));
        m.put("labels", lists.stream().filter(l -> jids.stream().anyMatch(l.chats()::contains)).map(ChatLists.Entry::name).toList());
        return m;
    }

    static List<Map<String, Object>> labels(List<ChatLists.Entry> lists) {
        return lists.stream().map(l -> {
            var m = new LinkedHashMap<String, Object>();
            m.put("id", l.id());
            m.put("name", l.name());
            m.put("editable", l.editable());
            m.put("chats", l.chats().stream().sorted().toList());
            return (Map<String, Object>) m;
        }).toList();
    }

    /** The list named by its id, or else by its name in any case; it must be one a chat can be put on from here. */
    static ChatLists.Entry find(List<ChatLists.Entry> lists, String wanted) {
        var found = lists.stream().filter(l -> l.id().equals(wanted)).toList();
        if (found.isEmpty()) found = lists.stream().filter(l -> l.name().equalsIgnoreCase(wanted)).toList();
        if (found.size() != 1) throw new IllegalArgumentException("no single label or list '" + wanted + "': see 'whatsappcli labels' and use the id");
        if (!found.getFirst().editable()) throw new IllegalArgumentException(ChatLists.viewOnly(found.getFirst().name()));
        return found.getFirst();
    }

    static Object pin(Hub hub, JsonObject b) throws Exception {
        var chat = require(b, "chat");
        ChatStates.pin(hub, chat, flag(b, "pinned"));
        return state(hub.index.db(), hub.account, hub.lists.all(), chat);
    }

    static Object mark(Hub hub, JsonObject b) throws Exception {
        var chat = require(b, "chat");
        ChatStates.mark(hub, chat, flag(b, "read"));
        return state(hub.index.db(), hub.account, hub.lists.all(), chat);
    }

    static Object label(Hub hub, JsonObject b) throws Exception {
        var chat = require(b, "chat");
        var on = flag(b, "on");
        hub.lists.set(hub, find(hub.lists.all(), require(b, "label")).id(), chat, on);
        return state(hub.index.db(), hub.account, hub.lists.all(), chat);
    }

    /** Never defaulted: a request that does not say which way must change nothing. */
    static boolean flag(JsonObject b, String field) {
        var v = Json.bool(b, field);
        if (v == null) throw new IllegalArgumentException("'" + field + "' is required: true or false");
        return v;
    }

    private static String require(JsonObject b, String field) {
        var v = Json.str(b, field);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("'" + field + "' is required");
        return v;
    }
}
