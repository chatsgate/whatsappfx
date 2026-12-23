package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.Accounts;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.wire.Paths2;
import com.google.gson.JsonObject;

import module java.base;

/**
 * Two numbers, Personal (green) and Work (blue), in a SCRATCH home with made-up chats (Asha, Ravi, Meera, ...) and fictional
 * 555-01xx numbers. Nothing is started: no connector, no network, no WhatsApp. Refuses to run on the live home.
 */
public final class PreviewData {

    static final String PERSONAL = "#21c063", WORK = "#58a6ff";

    private PreviewData() {}

    public static Accounts open() throws Exception {
        var env = System.getenv(Paths2.HOME_ENV);
        var live = Path.of(System.getProperty("user.home"), "chatsgate", "whatsappfx");
        if (env == null || env.isBlank() || Path.of(env).toAbsolutePath().normalize().equals(live.toAbsolutePath().normalize()))
            throw new IllegalStateException("set " + Paths2.HOME_ENV + " to a scratch folder; the live home is never used for pictures");
        var home = Paths2.home();
        Files.createDirectories(home);
        Files.writeString(Paths2.accountsFile(), "[{\"id\":\"default\",\"title\":\"Personal\",\"colour\":\"" + PERSONAL + "\"},"
                + "{\"id\":\"work\",\"title\":\"Work\",\"colour\":\"" + WORK + "\"}]");
        var accounts = new Accounts(Config.load());
        personal(accounts.all().get(0));
        work(accounts.all().get(1));
        return accounts;
    }

    static void personal(Hub h) {
        var today = LocalDate.now();
        var asha = person("15550100001");
        chat(h, asha, "Asha", 0, at(today, 10, 41));
        msg(h, asha, "a1", false, at(today, 10, 32), "Are we still on for Saturday?", "Asha");
        msg(h, asha, "a2", true, at(today, 10, 35), "Yes. I will bring the maps.", null);
        msg(h, asha, "a3", false, at(today, 10, 38), "Great, see you at nine at the station.", "Asha");
        msg(h, asha, "a4", true, at(today, 10, 41), "Sending the file now", null);
        one(h, "15550100002", "Ravi", 3, at(today, 10, 12), "Can you call me after lunch?", false);
        one(h, "15550100003", "Meera", 0, at(today.minusDays(1), 18, 20), "Thanks, got it. See you Friday", false);
        var club = "120363000000000001@g.us";
        chat(h, club, "Book club", 1, at(today.minusDays(2), 19, 5));
        var m = msg(h, club, "b1", false, at(today.minusDays(2), 19, 5), "Next one is on the 14th", "Meera");
        m.addProperty("sender", person("15550100003"));
        h.ingest.message(m);
        one(h, "15550100004", "Kiran", 0, at(today.minusDays(3), 9, 0), "Photo", false);
        one(h, "15550100005", "Dev", 0, at(today.minusDays(4), 12, 30), "See you at the station", true);
        one(h, "15550100006", "Lena", 0, at(today.minusDays(5), 8, 15), "Happy birthday!", false);
        one(h, "15550100007", "Tom", 0, at(today.minusDays(6), 16, 45), "See you there", false);
    }

    static void work(Hub h) {
        var today = LocalDate.now();
        var ravi = person("15550100002");
        chat(h, ravi, "Ravi", 2, at(today, 9, 50));
        msg(h, ravi, "w1", false, at(today, 9, 40), "Are you free at 4?", "Ravi");
        msg(h, ravi, "w2", true, at(today, 9, 45), "Yes, see you then.", null);
        msg(h, ravi, "w3", false, at(today, 9, 50), "The March figures are ready.", "Ravi");
        one(h, "15550100001", "Asha", 0, at(today.minusDays(1), 15, 0), "Thanks!", false);
    }

    public static String person(String digits) { return digits + "@s.whatsapp.net"; }

    static long at(LocalDate d, int h, int m) { return d.atTime(h, m).atZone(ZoneId.systemDefault()).toEpochSecond(); }

    static void one(Hub h, String digits, String name, int unread, long ts, String text, boolean mine) {
        var jid = person(digits);
        chat(h, jid, name, unread, ts);
        msg(h, jid, name.toLowerCase(Locale.ROOT) + ts, mine, ts, text, mine ? null : name);
    }

    static void chat(Hub h, String jid, String name, int unread, long ts) {
        var c = new JsonObject();
        c.addProperty("jid", jid);
        c.addProperty("name", name);
        c.addProperty("unreadCount", unread);
        c.addProperty("lastMsgTs", ts);
        if (jid.endsWith("@s.whatsapp.net")) c.addProperty("pn", jid.substring(0, jid.indexOf('@')));
        h.ingest.chat(c);
        var p = new JsonObject();
        p.addProperty("jid", jid);
        p.addProperty("fullName", name);
        h.ingest.contact(p);
    }

    static JsonObject msg(Hub h, String chat, String id, boolean mine, long ts, String text, String from) {
        var m = new JsonObject();
        m.addProperty("chat", chat);
        m.addProperty("id", id);
        m.addProperty("fromMe", mine);
        m.addProperty("isGroup", chat.endsWith("@g.us"));
        m.addProperty("ts", ts);
        m.addProperty("type", "text");
        m.addProperty("text", text);
        m.addProperty("source", "history");
        if (from != null) { m.addProperty("pushName", from); m.addProperty("sender", chat.endsWith("@g.us") ? "" : chat); }
        h.ingest.message(m);
        return m;
    }
}
