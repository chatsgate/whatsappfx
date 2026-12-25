package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.wire.PatientMove;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.DaemonClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * WhatsApp's lists and Business labels of one number, as the phone tells them, kept in {@code lists.json}: each has a name, a type
 * and its chats. "favorites" holds the Favourites, which WhatsApp sends as one whole set.
 */
public final class ChatLists {

    public static final String FAVORITES = "favorites";
    /** Types WhatsApp makes for its own filters (this app has its own) or for things that are not lists of chats. */
    private static final Set<String> HIDDEN = Set.of("UNREAD", "GROUPS", "ARCHIVED", "LOCKED", "DRAFTED", "CHANNELS",
            "AI_HANDOFF", "AI_RESPONDING", "INVITES", "MENTIONS_AND_REPLIES", "REQUESTS", "ONE_ON_ONE");

    /** {@code editable}: a chat can be put on it or taken off from here. */
    public record Entry(String id, String name, long order, Set<String> chats, boolean editable) {}

    private final Path file;
    private JsonObject root;

    public ChatLists(Path file) {
        this.file = file;
    }

    /** A {@code list}, {@code listchat} or {@code favorites} event. */
    synchronized void apply(String event, JsonObject d) {
        var lists = lists();
        switch (event) {
            case "list" -> {
                var l = list(lists, Json.str(d, "id"));
                for (var k : new String[]{"name", "type", "order", "deleted"}) if (d.has(k)) l.add(k, d.get(k));
            }
            case "listchat" -> {
                var chats = chats(list(lists, Json.str(d, "id")));
                for (var k : new String[]{"jid", "alt"}) {
                    var jid = Json.str(d, k);
                    if (jid == null || jid.isEmpty()) continue;
                    var kept = new JsonArray();
                    for (var c : chats) if (!c.getAsString().equals(jid)) kept.add(c);
                    if (Boolean.TRUE.equals(Json.bool(d, "on"))) kept.add(jid);
                    chats.asList().clear();
                    chats.addAll(kept);
                }
            }
            case "favorites" -> {
                var l = list(lists, FAVORITES);
                l.addProperty("name", "Favourites");
                l.addProperty("type", "FAVORITES_SET");
                l.add("chats", d.get("jids"));
            }
            default -> { return; }
        }
        save();
    }

    /** What to show, in the phone's order. */
    public synchronized List<Entry> all() {
        var out = new ArrayList<Entry>();
        for (Map.Entry<String, com.google.gson.JsonElement> e : lists().entrySet()) {
            var l = e.getValue().getAsJsonObject();
            var name = Json.str(l, "name");
            var type = Json.str(l, "type");
            if (name == null || name.isBlank() || Boolean.TRUE.equals(Json.bool(l, "deleted")) || type != null && HIDDEN.contains(type)) continue;
            var chats = new java.util.HashSet<String>();
            chats(l).forEach(c -> chats.add(c.getAsString()));
            var order = Json.num(l, "order");
            out.add(new Entry(e.getKey(), name, order == null ? 0 : order, chats, !favourites(e.getKey(), name, type)));
        }
        out.sort(Comparator.comparingLong(Entry::order).thenComparing(Entry::name));
        return out;
    }

    /** Any kind of Favourites list: a change made here does not reach the phone, so these are only shown. */
    static boolean favourites(String id, String name, String type) {
        return FAVORITES.equals(id) || type != null && type.startsWith("FAVORITES") || name.strip().matches("(?i)favou?rites");
    }

    public static String viewOnly(String name) {
        return "'" + name + "' can only be viewed here: add or remove favourites on the phone";
    }

    /** Tells WhatsApp, then writes it here. */
    public void set(Hub hub, String id, String chat, boolean on) throws Exception {
        hub.requireLinked();
        for (var l : all()) if (l.id().equals(id) && !l.editable()) throw new IllegalArgumentException(viewOnly(l.name()));
        var reply = hub.connector.call("list.set", Map.of("chat", chat, "list", id, "on", on), 120);
        if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
        var d = new JsonObject();
        d.addProperty("id", id);
        d.addProperty("jid", chat);
        var both = Pairs.both(hub.index.db(), hub.account, chat);
        if (both.size() > 1) d.addProperty("alt", both.getLast());
        d.addProperty("on", on);
        apply("listchat", d);
    }

    private static JsonObject list(JsonObject lists, String id) {
        if (!lists.has(id)) lists.add(id, new JsonObject());
        return lists.getAsJsonObject(id);
    }

    private static JsonArray chats(JsonObject list) {
        if (!list.has("chats")) list.add("chats", new JsonArray());
        return list.getAsJsonArray("chats");
    }

    private JsonObject lists() {
        if (root != null) return root;
        try {
            if (Files.exists(file)) root = DaemonClient.GSON.fromJson(Files.readString(file), JsonObject.class);
        } catch (IOException | RuntimeException e) {
            Log.warn("lists not read: " + e.getMessage());
        }
        if (root == null) root = new JsonObject();
        return root;
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            var tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, DaemonClient.GSON.toJson(root));
            PatientMove.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Log.warn("lists not saved: " + e.getMessage());
        }
    }
}
