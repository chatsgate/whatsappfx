package chatsgate.whatsappfx.android;

import com.github.auties00.cobalt.store.linked.protobuf.persistent.whatsmeow.SqliteFile;
import com.google.gson.JsonObject;

import module java.base;

/**
 * Reads a decrypted Android WhatsApp or WhatsApp Business backup (msgstore.db, and wa.db and the Media folder when they are there) and tells what
 * it holds as the events a live connector tells: contact, chat and message, each message with source "import". It needs no key and no network.
 *
 * <p>Messages come grouped by chat (oldest first within a chat), each chat's reactions, edits and deletes right after its messages, so the reader
 * can write one chat's journal in one go. The order is made from the numbers alone; a message is read when its turn comes, so a large backup needs
 * little memory.
 */
public final class AndroidBackup implements AutoCloseable {
    private final Consumer<JsonObject> each;
    private final long sinceMs;
    private final String mediaBase;
    private final SqliteFile db, wa;
    private final Names names;
    private final Map<String, Integer> counts = new TreeMap<>();
    private final Messages messages;
    private final Row.Finder chatRows;
    private final Map<Long, List<Reaction>> reactions = new HashMap<>();
    private final Map<Long, Call> calls = new LinkedHashMap<>();
    private final Map<String, List<String>> labels = new HashMap<>();
    private final Set<String> labelled = new HashSet<>();
    private JsonObject pendingChat; // the record of the chat being read, until its first message is told
    private long rows;

    record Reaction(boolean fromMe, String key, Long sender, long ts, String emoji, long sentTs, String target, boolean targetFromMe, Long targetSender) {}

    static final class Call {
        String id, chat;
        boolean fromMe, video, group, used;
        long ts, seconds;
    }

    /** Reads all of it. {@code since} (a day, YYYY-MM-DD, or unix seconds) and {@code number} (the backup's own) may be null. */
    public static void read(String from, String since, String number, Consumer<JsonObject> each) throws IOException {
        var store = store(Path.of(from));
        try (var backup = new AndroidBackup(store, base(Path.of(from), store), since(since), number == null ? "" : number.replaceAll("\\D", ""), each)) {
            backup.run();
        }
    }

    private AndroidBackup(Path store, String mediaBase, long sinceMs, String own, Consumer<JsonObject> each) throws IOException {
        this.each = each;
        this.sinceMs = sinceMs;
        this.mediaBase = mediaBase;
        db = new SqliteFile(store, null, false);
        SqliteFile people = null;
        var beside = store.resolveSibling("wa.db");
        if (Files.isRegularFile(beside)) try {
            people = new SqliteFile(beside, null, false);
        } catch (IOException unread) {
            count("contactsNotRead");
        }
        wa = people;
        names = new Names(db);
        chatRows = Row.finder(db, "chat", "_id");
        messages = new Messages(this, db, names, own.isEmpty() ? "" : own + "@s.whatsapp.net", new MediaFinder(mediaBase));
    }

    /** The database itself, or a folder of the usual layouts. An encrypted backup is refused by name: its key is the one thing that cannot be found here. */
    private static Path store(Path from) throws IOException {
        if (!Files.exists(from)) throw new IOException("no such file or folder: " + from);
        if (!Files.isDirectory(from)) return plain(from);
        for (var each : List.of("msgstore.db", "db/msgstore.db", "Databases/msgstore.db", "databases/msgstore.db")) if (Files.isRegularFile(from.resolve(each))) return plain(from.resolve(each));
        for (var each : List.of("msgstore.db.crypt15", "db/encrypted-original/msgstore.db.crypt15", "Databases/msgstore.db.crypt15", "msgstore.db.crypt14")) if (Files.isRegularFile(from.resolve(each)))
            throw new IOException("only an encrypted backup (msgstore.db.crypt14/15) is here: decrypt it first with the backup's 64-digit key; this importer reads the decrypted msgstore.db");
        throw new IOException("no msgstore.db in " + from + " (looked in it, db/ and Databases/)");
    }

    private static Path plain(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            if (!new String(in.readNBytes(16), StandardCharsets.ISO_8859_1).equals("SQLite format 3\0"))
                throw new IOException(file.getFileName() + " is not a plain SQLite database (an encrypted backup has to be decrypted first)");
        }
        return file.toAbsolutePath();
    }

    private static String base(Path from, Path store) {
        for (var each : Arrays.asList(from.toAbsolutePath(), store.getParent(), store.getParent().getParent())) if (each != null && Files.isDirectory(each.resolve("Media"))) return each.toString();
        return "";
    }

    private static long since(String text) throws IOException {
        if (text == null || text.isBlank()) return 0;
        try {
            return text.strip().matches("\\d+") ? Long.parseLong(text.strip()) * 1000 : LocalDate.parse(text.strip()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        } catch (DateTimeException | NumberFormatException error) {
            throw new IOException("--since wants YYYY-MM-DD or unix seconds, got \"" + text + "\"");
        }
    }

    private void run() throws IOException {
        if (!db.has("message")) throw new IOException("this database has no 'message' table: it is not a msgstore.db, or it is the older layout (table 'messages', before 2022), which this importer does not read");
        var order = order();
        reactions();
        calls();
        for (var file : Arrays.asList(db, wa)) if (file != null) labels(file);
        contacts();
        chats(order);
        for (var call : calls.values().stream().filter(call -> !call.used).sorted(Comparator.comparing((Call call) -> call.chat).thenComparingLong(call -> call.ts)).toList()) messages.call(call.chat, call);
        // a labelled chat with no message to bring (a customer tagged but only system lines) still gets its record
        labels.keySet().stream().filter(key -> !labelled.contains(key)).sorted().forEach(key -> emit("chat", object("jid", key, "labels", labelsOf(key), "unreadCount", 0, "source", "import")));
        progress();
        var all = new JsonObject();
        counts.forEach(all::addProperty);
        var done = object("rows", rows);
        done.add("counts", all);
        emit("import.done", done);
    }

    /** Every message to read, as chat, sort number and id, in the order to tell them; and the size of the backup, told at once. */
    private List<long[]> order() throws IOException {
        var order = new ArrayList<long[]>();
        var span = new long[]{Long.MAX_VALUE, 0};
        var row = new Row(db, "message");
        db.each("message", values -> {
            row.values = values;
            var ts = row.number("timestamp");
            if (ts == null || ts < sinceMs) return;
            order.add(new long[]{row.whole("chat_row_id"), row.number("sort_id") == null ? Long.MIN_VALUE : row.number("sort_id"), row.whole("_id")});
            if (ts > 0) span[0] = Math.min(span[0], ts);
            span[1] = Math.max(span[1], ts);
        });
        order.sort(Comparator.<long[]>comparingLong(each -> each[0]).thenComparingLong(each -> each[1]).thenComparingLong(each -> each[2]));
        var chats = 0;
        for (var i = 0; i < order.size(); i++) if (i == 0 || order.get(i)[0] != order.get(i - 1)[0]) chats++;
        emit("import.meta", object("format", "android-msgstore", "messages", order.size(), "chats", chats, "from", span[0] == Long.MAX_VALUE ? 0 : span[0] / 1000, "to", span[1] / 1000,
                "media", !mediaBase.isEmpty(), "contacts", wa != null));
        return order;
    }

    private void chats(List<long[]> order) throws IOException {
        var chat = Long.MIN_VALUE;
        String key = "";
        var later = new ArrayList<JsonObject>(); // the edits and deletes that follow the chat's messages
        var first = true;
        for (var each : order) {
            if (first || each[0] != chat) {
                endChat(chat, key, later);
                chat = each[0];
                key = beginChat(chat);
                first = false;
            }
            if (key.isEmpty()) count("skippedNoChat");
            else messages.tell(key, each[2], later);
            if (++rows % 5000 == 0) progress();
        }
        endChat(chat, key, later);
    }

    /** The chat's address; "" when the backup has no chat or no address for it. */
    private String beginChat(long number) throws IOException {
        pendingChat = null;
        var row = chatRows.find(number);
        var key = row == null || row.number("jid_row_id") == null ? "" : names.chat(row.whole("jid_row_id"));
        if (key.isEmpty()) return key;
        // told with its first message: a chat holding only system lines (about half of them in a business number's backup) is not one
        pendingChat = object("jid", key, "archived", row.yes("archived"), "unreadCount", 0, "source", "import");
        putIf(pendingChat, "name", row.text("subject"));
        putIf(pendingChat, "labels", labelsOf(key));
        return key;
    }

    /** What later messages did to this chat's messages (edits, deletes, reactions), after them. */
    private void endChat(long number, String key, List<JsonObject> later) {
        if (!key.isEmpty()) {
            later.forEach(each -> emit("message", each));
            for (var each : Objects.requireNonNullElse(reactions.remove(number), List.<Reaction>of())) {
                emit("message", messages.reaction(key, each));
                count("reactions");
            }
        }
        later.clear();
        pendingChat = null;
    }

    private void reactions() throws IOException {
        if (!db.has("message_add_on_reaction") || !db.has("message_add_on")) return;
        var one = new Row(db, "message_add_on_reaction");
        var all = new ArrayList<Object[]>(); // chat and reaction
        var add = Row.finder(db, "message_add_on", "_id");
        var parent = Row.finder(db, "message", "_id");
        Row.each(one, () -> {
            var on = add.find(one.whole("message_add_on_row_id"));
            if (on == null || on.number("timestamp") == null || on.whole("timestamp") < sinceMs) return;
            var target = on.number("parent_message_row_id") == null ? null : parent.find(on.whole("parent_message_row_id"));
            if (target == null || on.text("key_id").isEmpty() || target.text("key_id").isEmpty() || target.number("timestamp") == null) return;
            // a reaction is never older than its message, and the app reads a chat's reactions from its oldest message on
            all.add(new Object[]{on.whole("chat_row_id"), on.whole("timestamp"), new Reaction(on.yes("from_me"), on.text("key_id"), on.number("sender_jid_row_id"), Math.max(on.whole("timestamp"), target.whole("timestamp")),
                    one.text("reaction"), one.whole("sender_timestamp"), target.text("key_id"), target.yes("from_me"), target.number("sender_jid_row_id"))});
        });
        all.sort(Comparator.comparingLong(each -> (Long) each[1]));
        for (var each : all) reactions.computeIfAbsent((Long) each[0], _ -> new ArrayList<>()).add((Reaction) each[2]);
    }

    private void calls() throws IOException {
        if (!db.has("call_log")) return;
        var row = new Row(db, "call_log");
        Row.each(row, () -> {
            if (row.number("timestamp") == null || row.whole("timestamp") < sinceMs) return;
            var call = new Call();
            call.id = row.text("call_id");
            call.fromMe = row.yes("from_me");
            call.video = row.yes("video_call");
            call.group = row.whole("group_jid_row_id") > 0;
            call.chat = names.chat(row.whole(call.group ? "group_jid_row_id" : "jid_row_id"));
            call.ts = row.whole("timestamp");
            call.seconds = row.whole("duration");
            if (!call.id.isEmpty() && !call.chat.isEmpty()) calls.put(row.whole("_id"), call);
        });
    }

    Call call(Long number) { return number == null ? null : calls.get(number); }

    /** The names the backup holds, under the linked-device id and under the phone number both: a chat is filed under its number, a group sender may be named by either. */
    private void contacts() throws IOException {
        if (db.has("lid_display_name")) {
            var row = new Row(db, "lid_display_name");
            Row.each(row, () -> {
                for (var jid : List.of(names.jid(row.whole("lid_row_id")), names.phone(row.whole("lid_row_id")))) if (!jid.isEmpty() && !row.text("display_name").isEmpty()) {
                    emit("contact", object("jid", jid, "pushName", row.text("display_name"), "source", "import"));
                    count("contacts");
                }
            });
        }
        if (wa == null || !wa.has("wa_contacts")) return;
        var row = new Row(wa, "wa_contacts");
        Row.each(row, () -> {
            String full = row.text("display_name"), first = row.text("given_name"), push = row.text("wa_name");
            if (!row.text("jid").contains("@") || (full + first + push).isEmpty()) return;
            var data = object("jid", row.text("jid"), "source", "import");
            putIf(data, "fullName", full);
            putIf(data, "firstName", first);
            putIf(data, "pushName", push);
            emit("contact", data);
            count("contacts");
        });
    }

    /**
     * WhatsApp Business labels. The tables moved between app versions (msgstore.db or wa.db; "labeled_jid" with a jid row id or "labeled_jids" with the jid as
     * text), so whichever are there are read, and a database without them simply brings no labels. A label goes onto the chat's record, by name.
     */
    private void labels(SqliteFile file) throws IOException {
        var name = Stream.of("label_name", "name").filter(file.columns("labels")::contains).findFirst().orElse("");
        if (name.isEmpty()) return;
        var known = new HashMap<Long, String>();
        var label = new Row(file, "labels");
        Row.each(label, () -> known.put(label.whole("_id"), label.text(name).strip()));
        for (var table : List.of("labeled_jid", "labeled_jids")) {
            var column = Stream.of("jid_row_id", "jid").filter(file.columns(table)::contains).findFirst().orElse("");
            if (column.isEmpty()) continue;
            var row = new Row(file, table);
            Row.each(row, () -> {
                var key = column.equals("jid") ? row.text("jid") : names.chat(row.whole("jid_row_id"));
                var text = known.getOrDefault(row.whole("label_id"), "");
                var of = labels.getOrDefault(key, List.of());
                if (key.isEmpty() || text.isEmpty() || of.contains(text)) return;
                labels.computeIfAbsent(key, _ -> new ArrayList<>()).add(text);
                count("labelled");
            });
        }
    }

    private String labelsOf(String key) { return String.join(", ", labels.getOrDefault(key, List.of())); }

    void count(String what) { counts.merge(what, 1, Integer::sum); }

    private void progress() { emit("import.progress", object("rows", rows)); }

    void emit(String name, JsonObject data) {
        if (name.equals("message") && pendingChat != null) {
            var chat = pendingChat;
            pendingChat = null;
            if (chat.has("labels")) labelled.add(chat.get("jid").getAsString());
            emit("chat", chat);
            count("chats");
        }
        var event = object("event", name);
        event.add("data", data);
        each.accept(event);
    }

    static JsonObject object(Object... pairs) {
        var object = new JsonObject();
        for (var i = 0; i < pairs.length; i += 2) switch (pairs[i + 1]) {
            case null -> { }
            case Boolean yes -> object.addProperty((String) pairs[i], yes);
            case Number number -> object.addProperty((String) pairs[i], number);
            case JsonObject inner -> object.add((String) pairs[i], inner);
            case Object text -> object.addProperty((String) pairs[i], text.toString());
        }
        return object;
    }

    static void putIf(JsonObject object, String name, String text) {
        if (!text.isEmpty()) object.addProperty(name, text);
    }

    @Override
    public void close() throws IOException {
        try (db) {
            if (wa != null) wa.close();
        }
    }
}
