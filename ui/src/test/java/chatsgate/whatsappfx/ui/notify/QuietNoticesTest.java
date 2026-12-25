package chatsgate.whatsappfx.ui.notify;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.Leaks;
import chatsgate.whatsappfx.ui.PreviewData;
import chatsgate.whatsappfx.ui.chat.Live;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The quiet test (PRP 002Q): a call or a message from the app's own other number shows nothing; anyone else's shows as always. */
class QuietNoticesTest {

    static final String OWN = "15550100099", OWN_LID = "99990100099", STRANGER = "15550100001";

    @Test
    void ownNumbersAreQuietAndOthersAreNot() throws Exception {
        assumeTrue(Leaks.headless(), "a card is shown: only with -Pheadless");
        Leaks.start();
        var accounts = PreviewData.open();
        Hub hub = accounts.all().get(0), other = accounts.all().get(1);
        linked(other);
        hub.config.callNotice("card"); // never a sound from a test
        hub.config.quietTest(1);
        try {
            Notices.call(hub, offer("own", OWN + "@s.whatsapp.net", OWN + "@s.whatsapp.net"));
            Notices.call(hub, offer("ownlid", OWN_LID + "@lid", OWN_LID + ":3@lid"));
            Notices.call(hub, offer("stranger", STRANGER + "@s.whatsapp.net", STRANGER + "@s.whatsapp.net"));
            assertFalse(card("own") || card("ownlid"), "no card for an own number");
            assertTrue(card("stranger"), "anyone else's call rings as always");

            var told = new CopyOnWriteArrayList<String>();
            Live.install(hub, (title, text, chat) -> told.add(chat));
            hub.onMessage.accept(message("m1", OWN + "@s.whatsapp.net", OWN + "@s.whatsapp.net"), true);
            hub.onMessage.accept(message("m2", "120363000000000001@g.us", OWN + "@s.whatsapp.net"), true);
            Thread.sleep(6000);
            assertEquals(List.of(), told, "no notice for an own number's message, also in a group");
            hub.onMessage.accept(message("m3", STRANGER + "@s.whatsapp.net", STRANGER + "@s.whatsapp.net"), true);
            Thread.sleep(6000);
            assertEquals(List.of(STRANGER + "@s.whatsapp.net"), told);

            hub.config.quietTest(0);
            Notices.call(hub, offer("later", OWN + "@s.whatsapp.net", OWN + "@s.whatsapp.net"));
            assertTrue(card("later"), "with the quiet test off an own number rings too");
        } finally {
            hub.config.quietTest(0);
            Leaks.fx(() -> { for (var id : List.of("stranger", "later")) { var c = Cards.find("call:" + id); if (c != null) Cards.remove(c); } return null; });
        }
    }

    static boolean card(String id) throws Exception { return Leaks.fx(() -> Cards.find("call:" + id) != null); }

    @SuppressWarnings("unchecked")
    static void linked(Hub h) throws Exception {
        var f = Hub.class.getDeclaredField("lastStatus");
        f.setAccessible(true);
        var s = new JsonObject();
        s.addProperty("jid", OWN + ":7@s.whatsapp.net");
        s.addProperty("lid", OWN_LID + ":7@lid");
        ((AtomicReference<JsonObject>) f.get(h)).set(s);
    }

    static JsonObject offer(String id, String chat, String sender) {
        var call = new JsonObject();
        call.addProperty("callId", id);
        call.addProperty("state", "offer");
        var d = new JsonObject();
        d.add("call", call);
        d.addProperty("fromMe", false);
        d.addProperty("chat", chat);
        d.addProperty("sender", sender);
        return d;
    }

    static JsonObject message(String id, String chat, String sender) {
        var d = new JsonObject();
        d.addProperty("id", id);
        d.addProperty("chat", chat);
        d.addProperty("sender", sender);
        d.addProperty("fromMe", false);
        d.addProperty("source", "live");
        d.addProperty("ts", System.currentTimeMillis() / 1000);
        d.addProperty("text", "made up");
        return d;
    }
}
