package chatsgate.whatsappfx.daemon.forward;

import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.model.WaMessage;
import chatsgate.whatsappfx.daemon.Columns;
import chatsgate.whatsappfx.daemon.Pairs;
import chatsgate.whatsappfx.daemon.Sql;
import chatsgate.whatsappfx.daemon.Twins;
import chatsgate.whatsappfx.daemon.timeline.Bodies;
import chatsgate.whatsappfx.daemon.timeline.Timeline;
import com.arcadedb.database.Database;
import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.obj;
import static chatsgate.whatsappfx.daemon.Sql.esc;

/**
 * The messages picked in one chat, read as the chat shows them (through {@link Timeline}: an edit applied, a delete or a call
 * known) with their journal lines, oldest first, which is the order they are forwarded in. An id the chat does not hold comes
 * back refused, so nothing asked for is silently dropped.
 */
public final class Items {

    private Items() {}

    public static List<Item> read(Database db, Journal journal, String account, String chat, Collection<String> ids, long now) {
        var want = new LinkedHashSet<>(ids);
        if (want.isEmpty()) return List.of();
        var rows = Twins.newest(Pairs.chat(db, account, chat).stream().map(jid -> stored(db, account, jid, want)).toList(), Integer.MAX_VALUE, false);
        var merged = Timeline.view(db, journal, account, chat, rows, now);
        var lines = Timeline.lines(db, journal, account, chat, merged);
        var out = new ArrayList<Item>();
        for (var m : merged.reversed()) {
            var id = str(m.get("id"));
            if (want.remove(id)) out.add(item(str(m.get("chat")), m, lines.get(id)));
        }
        for (var id : want) out.add(new Item().id(id).chat(chat).refused("not found in this chat"));
        return out;
    }

    private static List<Map<String, Object>> stored(Database db, String account, String chat, Collection<String> ids) {
        var keys = String.join(", ", ids.stream().map(id -> "'" + esc(WaMessage.keyOf(account, chat, id)) + "'").toList());
        var rows = new ArrayList<Map<String, Object>>();
        for (var r : Sql.all(db, "select from WaMessage where key in [" + keys + "]")) {
            var m = new LinkedHashMap<String, Object>();
            r.forEach((k, v) -> m.put(Columns.printedName(WaMessage.__, k), v));
            rows.add(m);
        }
        return rows;
    }

    static Item item(String chat, Map<String, Object> row, JsonObject line) {
        var it = new Item().id(str(row.get("id"))).chat(chat).ts(num(row.get("ts"))).fromMe(Boolean.TRUE.equals(row.get("fromMe")))
                .text(str(row.get("text")) == null ? "" : str(row.get("text"))).mediaState(str(row.get("mediaState"))).size(num(row.get("size")));
        if (row.get("call") != null) return it.refused("a call cannot be forwarded");
        if (Boolean.TRUE.equals(row.get("deleted"))) return it.refused("a deleted message cannot be forwarded");
        var body = obj(line, "body");
        if (body == null && str(row.get("mediaKind")) == null && !it.text().isBlank()) body = Content.text(it.text());
        var why = Content.refusal(body);
        if (why != null) return it.refused(why);
        if (Boolean.TRUE.equals(row.get("edited"))) body = Content.withText(body, it.text());
        it.body(body.toString()).kind(Content.kind(Content.inner(body))).score(Bodies.forwarded(body)).keys(Content.keys(body));
        if (it.media()) it.local(local(row, line));
        return it;
    }

    /** The filed download when it is there, else the file we sent it from when that is still where it was. */
    static String local(Map<String, Object> row, JsonObject line) {
        var path = str(row.get("localPath"));
        if (path != null && "done".equals(str(row.get("mediaState"))) && Files.isRegularFile(Path.of(path))) return path;
        var sent = Json.str(obj(line, "media"), "sentFrom");
        return sent != null && Files.isRegularFile(Path.of(sent)) ? sent : null;
    }

    static String str(Object v) { return v == null ? null : String.valueOf(v); }

    static long num(Object v) { return v instanceof Number n ? n.longValue() : 0; }
}
