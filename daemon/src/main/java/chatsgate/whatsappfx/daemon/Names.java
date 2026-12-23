package chatsgate.whatsappfx.daemon;

import com.google.gson.JsonObject;
import com.arcadedb.database.Database;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.core.google.NameRules;
import chatsgate.whatsappfx.core.model.WaChat;
import chatsgate.whatsappfx.core.model.WaContact;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static datapotter.arcadedbhelper.Query.query;
import static datapotter.arcadedbhelper.Upsert.upsert;

/**
 * Gives nameless chats their names.
 *
 * <p>History sync addresses chats by LID while the contact list is keyed by phone number, so a fresh
 * sync leaves most chats as bare identifiers. This asks the account what it knows and writes the
 * answer into the index, so it costs one pass rather than a re-sync.
 */
public final class Names {

    private static final int BATCH = 200;

    private Names() {}

    public static Map<String, Object> sync(Hub hub) throws Exception {
        var contacts = contacts(hub);
        var named = resolveChats(hub);
        var out = new LinkedHashMap<String, Object>();
        out.put("contacts", contacts);
        out.put("chatsNamed", named);
        out.put("groupsNamed", groups(hub));
        return out;
    }

    /**
     * Every group this account is in, named, in one call. History sync wrote a chat row only for the chats that existed
     * then, so a group joined or first heard from later had messages and no name, and the chats window showed it as
     * "Group 1203…". Run on every connect; cheap (one request, a few dozen rows).
     */
    public static int groups(Hub hub) throws Exception {
        var reply = hub.connector.call("groups", Map.of(), 120);
        if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
        var n = 0;
        for (var e : reply.getAsJsonArray("result")) {
            var g = e.getAsJsonObject();
            if (group(hub, Json.str(g, "jid"), Json.str(g, "name"))) n++;
        }
        Log.info("group names: " + n + " groups named");
        return n;
    }

    /** The phone numbers of the LID chats stored without one, so a search by number finds them and the person's two addresses are joined. Run on every connect. */
    public static int numbers(Hub hub) throws Exception {
        var pending = new ArrayList<String>();
        for (var c : query(hub.index.db(), WaChat.TYPEDEF).eq(WaChat.$account, hub.account).list()) {
            if (c.jid() != null && c.jid().endsWith("@lid") && (c.pn() == null || c.pn().isBlank())) pending.add(c.jid());
        }
        // and of those that have messages but no chat record
        for (var c : Queries.chats(hub.index.db(), hub.account, null, Sql.NO_CAP)) {
            if (Boolean.FALSE.equals(c.get("known")) && c.get("pn") == null && c.get("jid").toString().endsWith("@lid")) pending.add(c.get("jid").toString());
        }
        for (var i = 0; i < pending.size(); i += BATCH) resolve(hub, pending.subList(i, Math.min(pending.size(), i + BATCH)));
        return pending.size();
    }

    private static int resolve(Hub hub, List<String> jids) throws Exception {
        var reply = hub.connector.call("resolve", Map.of("jids", jids), 120);
        if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
        return apply(hub, reply.getAsJsonArray("result").asList().stream().map(e -> e.getAsJsonObject()).toList());
    }

    /** One group the index has no name for (a message arrived in it), looked up through the connector. */
    public static void group(Hub hub, String jid) {
        try {
            var reply = hub.connector.call("resolve", Map.of("jids", List.of(jid)), 60);
            if (!reply.get("ok").getAsBoolean()) return;
            for (var e : reply.getAsJsonArray("result")) group(hub, jid, Json.str(e.getAsJsonObject(), "name"));
        } catch (Exception ex) {
            Log.warn("group name for " + jid + " not found: " + ex.getMessage());
        }
    }

    static boolean group(Hub hub, String jid, String name) {
        if (jid == null || name == null || name.isBlank()) return false;
        var db = hub.index.db();
        db.transaction(() -> upsert(db, WaChat.TYPEDEF).key(WaChat.$key, WaChat.keyOf(hub.account, jid))
                .set(WaChat.$account, hub.account).set(WaChat.$jid, jid).set(WaChat.$isGroup, true)
                .set(WaChat.$name, name).save());
        return true;
    }

    /** Whether the index has a name for this chat. */
    public static boolean named(Hub hub, String jid) {
        var c = query(hub.index.db(), WaChat.TYPEDEF).eq(WaChat.$key, WaChat.keyOf(hub.account, jid)).firstOrNull();
        return c != null && c.name() != null && !c.name().isBlank();
    }

    /**
     * The contacts as this number's own WhatsApp store has them, so a saved name is known without anybody asking: a local read, run on
     * every connect. Only what changed is written, since a large account has tens of thousands. Returns how many there are.
     */
    static int contacts(Hub hub) throws Exception {
        var reply = hub.connector.call("contacts", Map.of(), 120);
        if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
        var rows = reply.getAsJsonArray("result").asList().stream().map(r -> r.getAsJsonObject()).toList();
        var written = store(hub.index.db(), hub.account, hub.ingest, rows);
        if (written > 0) ChatInfo.forget(hub.account);
        Log.info("contacts: " + rows.size() + " read, " + written + " new or changed");
        return rows.size();
    }

    static int store(Database db, String account, Ingest ingest, List<JsonObject> rows) {
        var changed = rows.stream().filter(r -> changed(db, account, r)).toList();
        for (var i = 0; i < changed.size(); i += BATCH) {
            var some = changed.subList(i, Math.min(changed.size(), i + BATCH));
            db.transaction(() -> some.forEach(ingest::contact));
        }
        return changed.size();
    }

    private static boolean changed(Database db, String account, JsonObject r) {
        var jid = Json.str(r, "jid");
        if (jid == null) return false;
        var had = query(db, WaContact.TYPEDEF).eq(WaContact.$key, WaContact.keyOf(account, jid)).firstOrNull();
        return had == null || news(r, "fullName", had.fullName()) || news(r, "firstName", had.firstName())
                || news(r, "businessName", had.businessName()) || news(r, "pushName", had.pushName());
    }

    private static boolean news(JsonObject r, String field, String had) {
        var now = Json.str(r, field);
        return now != null && !now.isBlank() && !now.equals(had);
    }

    /** What a resolved row may be stored as: a saved or business name as it is, a name the person gave themselves with its "~". */
    static String storable(JsonObject row) {
        var shown = NameRules.display(null, Json.str(row, "fullName"), Json.str(row, "businessName"), null, null);
        if (shown != null) return shown;
        var name = Json.str(row, "name");
        if (name == null || name.isBlank()) return null;
        return name.equals(Json.str(row, "pushName")) ? NameRules.display(null, null, null, name, null) : name;
    }

    private static int resolveChats(Hub hub) throws Exception {
        var db = hub.index.db();
        var pending = new ArrayList<String>();
        for (var c : query(db, WaChat.TYPEDEF).eq(WaChat.$account, hub.account).list()) {
            if (c.name() == null || c.name().isBlank()) pending.add(c.jid());

        }
        var done = 0;
        for (var i = 0; i < pending.size(); i += BATCH) {
            done += resolve(hub, pending.subList(i, Math.min(pending.size(), i + BATCH)));
        }
        Log.info("name sync: " + done + " of " + pending.size() + " nameless chats resolved");
        return done;
    }

    private static int apply(Hub hub, List<JsonObject> rows) {
        var db = hub.index.db();
        var applied = 0;
        for (var row : rows) {
            var jid = Json.str(row, "jid");
            var name = storable(row);
            var pn = Json.str(row, "pn");
            if (jid == null || (name == null && pn == null)) continue;
            db.transaction(() -> {
                var u = upsert(db, WaChat.TYPEDEF).key(WaChat.$key, WaChat.keyOf(hub.account, jid))
                        .set(WaChat.$account, hub.account).set(WaChat.$jid, jid).set(WaChat.$isGroup, jid.endsWith("@g.us"));
                if (pn != null) u.set(WaChat.$pn, pn);
                if (name != null) u.set(WaChat.$name, name);
                u.save();
            });
            if (name != null) applied++;
        }
        return applied;
    }
}
