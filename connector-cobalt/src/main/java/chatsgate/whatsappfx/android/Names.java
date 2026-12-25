package chatsgate.whatsappfx.android;

import com.github.auties00.cobalt.store.linked.protobuf.persistent.whatsmeow.SqliteFile;

import module java.base;

/** The addresses of a backup, by their row numbers. */
final class Names {
    private record Jid(String user, String server, String raw) {}

    private final Map<Long, Jid> jids = new HashMap<>();
    private final Map<Long, Long> phones = new HashMap<>(); // of a linked-device id

    Names(SqliteFile db) throws IOException {
        if (db.has("jid")) {
            var row = new Row(db, "jid");
            Row.each(row, () -> jids.put(row.whole("_id"), new Jid(row.text("user"), row.text("server").intern(), row.text("raw_string"))));
        }
        if (db.has("jid_map")) {
            var row = new Row(db, "jid_map");
            Row.each(row, () -> phones.put(row.whole("lid_row_id"), row.whole("jid_row_id")));
        }
    }

    /** As WhatsApp addresses it, without a device part: user@server; "" when it is not known. */
    String jid(long number) {
        var jid = jids.get(number);
        if (jid == null) return "";
        if (jid.user.isEmpty() || jid.server.isEmpty()) return jid.raw;
        var device = jid.user.indexOf(':');
        return (device < 0 ? jid.user : jid.user.substring(0, device)) + "@" + jid.server;
    }

    /** The phone number's address behind a linked-device id, "" when the backup does not know it. */
    String phone(long number) {
        var jid = jids.get(number);
        var phone = phones.get(number);
        return jid == null || phone == null || !jid.server.equals("lid") ? "" : jid(phone);
    }

    /** A chat goes by its phone number when the backup knows it, so one person is one chat and an agent sees a number rather than a linked-device id. */
    String chat(long number) {
        var phone = phone(number);
        return phone.isEmpty() ? jid(number) : phone;
    }
}
