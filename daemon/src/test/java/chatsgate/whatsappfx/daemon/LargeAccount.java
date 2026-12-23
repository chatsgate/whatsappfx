package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.IndexDb;
import com.arcadedb.database.Database;

import java.util.Random;

/** A synthetic large account: 20,000 contacts, 3,000 chats, 500,000 messages. Every number is a fictional 555 one. */
final class LargeAccount {

    static final String ACCOUNT = "default";
    static final int CONTACTS = 20_000, CHATS = 3_000, MESSAGES = 500_000, BIG = 20_000;

    private LargeAccount() {}

    static String jid(int i) {
        return i % 10 == 0 ? "1203630000" + (100000 + i) + "@g.us" : i % 3 == 0 ? (900000000000L + i) + "@lid" : phone(i) + "@s.whatsapp.net";
    }

    static String phone(int i) {
        return String.valueOf(15550000000L + i);
    }

    static void make(Database db) {
        var r = new Random(7);
        db.begin();
        for (var i = 0; i < CONTACTS; i++) {
            var jid = phone(i) + "@s.whatsapp.net";
            db.newVertex("WaContact").set("key", ACCOUNT + "|" + jid).set("account", ACCOUNT).set("jid", jid)
                    .set("fullName", "Person " + i).set("pushName", "p" + i).save();
            if (i % 5000 == 4999) { db.commit(); db.begin(); }
        }
        for (var i = 0; i < CHATS; i++) {
            var jid = jid(i);
            var v = db.newVertex("WaChat").set("key", ACCOUNT + "|" + jid).set("account", ACCOUNT).set("jid", jid)
                    .set("isGroup", jid.endsWith("@g.us")).set("unreadCount", 0L);
            if (jid.endsWith("@g.us")) v.set("name", "Group " + i);
            v.save();
        }
        db.commit();
        db.begin();
        var now = 1_790_000_000L;
        for (var m = 0; m < MESSAGES; m++) {
            // chat 1 is very busy; the rest are skewed towards the low numbers, and each has at least one message
            var c = m < CHATS ? m : m < CHATS + BIG ? 1 : (int) (CHATS * Math.pow(r.nextDouble(), 2));
            var jid = jid(c);
            var v = db.newVertex("WaMessage").set("key", ACCOUNT + "|" + jid + "|M" + m).set("account", ACCOUNT).set("chat", jid)
                    .set("msgId", "M" + m).set("fromMe", m % 3 == 0).set("ts", now - MESSAGES * 60L + m * 60L).set("type", "text")
                    .set("text", "message number " + m + " with some ordinary words in it").set("joff", (long) m);
            if (jid.endsWith("@lid")) v.set("chatPn", phone(c) + "@s.whatsapp.net");
            if (m % 8 == 0) v.set("mediaKind", "image").set("mediaState", "none");
            v.save();
            if (m % 5000 == 4999) { db.commit(); db.begin(); }
        }
        db.commit();
    }

    /** The number address of every hidden-id chat gets a chat of its own with 20 older messages: about 900 people with two addresses. */
    static void split(Database db) {
        db.begin();
        for (var i = 0; i < CHATS; i++) {
            if (!jid(i).endsWith("@lid")) continue;
            var jid = phone(i) + "@s.whatsapp.net";
            db.newVertex("WaChat").set("key", ACCOUNT + "|" + jid).set("account", ACCOUNT).set("jid", jid).set("isGroup", false).set("unreadCount", 1L).save();
            for (var m = 0; m < 20; m++)
                db.newVertex("WaMessage").set("key", ACCOUNT + "|" + jid + "|S" + m).set("account", ACCOUNT).set("chat", jid).set("msgId", "S" + m)
                        .set("fromMe", false).set("ts", 1_700_000_000L + m).set("type", "text").set("text", "older").set("joff", (long) m).save();
        }
        db.commit();
    }

    static Database open() {
        return IndexDb.open().db();
    }
}
