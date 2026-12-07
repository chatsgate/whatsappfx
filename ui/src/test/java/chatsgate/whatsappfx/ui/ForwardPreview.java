package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewData.*;
import static chatsgate.whatsappfx.ui.chat.ComposeShots.focusBox;

import static chatsgate.whatsappfx.ui.chat.ForwardShots.*;

/**
 * PRP 001A: forwarding from the chats window. The message menu offers Forward…; Up in an empty write box reaches the messages, the
 * arrows move, Space ticks, a click ticks, the bar counts and Esc cancels; Enter opens "Forward to", where typing searches, Down
 * goes into the list, Space ticks a chat (five at most, one for a message forwarded many times) and Enter forwards, in order,
 * through a FAKE connector (nothing reaches WhatsApp); a failure stays on screen with its reason. Light and dark, pictures.
 * Headless, like {@link ThemePreview}, in a scratch home.
 */
public final class ForwardPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static final String FWD = person("15550100031");

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/forward-preview"));
        var accounts = PreviewData.open();
        var h = accounts.all().get(0);
        add(h);
        fake();
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) run(h, dark);
            failures(h);
            limits(h);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + ThemePreview.out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    /** A made-up chat to forward from: words with WhatsApp's marks, a picture (with its keys), our own line, a deleted one, a chain letter. */
    static void add(Hub h) {
        var today = LocalDate.now();
        chat(h, FWD, "Forward test", 0, at(today, 9, 40));
        body(h, "f1", false, at(today, 9, 30), "*Agenda* for _today_: ~old~ new", "{\"conversation\":\"*Agenda* for _today_: ~old~ new\"}");
        body(h, "f2", false, at(today, 9, 32), "The map", "{\"imageMessage\":{\"caption\":\"The map\",\"mimetype\":\"image/jpeg\",\"mediaKey\":\"AQID\","
                + "\"directPath\":\"/v/t62/x\",\"fileEncSHA256\":\"BAUG\",\"fileSHA256\":\"BwgJ\",\"fileLength\":\"2048\",\"width\":640,\"height\":480}}");
        body(h, "f3", true, at(today, 9, 34), "See you at the station", "{\"conversation\":\"See you at the station\"}");
        body(h, "f4", true, at(today, 9, 36), "wrong chat", "{\"conversation\":\"wrong chat\"}");
        body(h, "f5", true, at(today, 9, 37), "", "{\"protocolMessage\":{\"key\":{\"remoteJID\":\"" + FWD + "\",\"fromMe\":true,\"ID\":\"f4\"},\"type\":\"REVOKE\"}}");
        body(h, "f6", false, at(today, 9, 40), "Share this with everyone you know", "{\"extendedTextMessage\":{\"text\":\"Share this with everyone you know\","
                + "\"contextInfo\":{\"isForwarded\":true,\"forwardingScore\":7}}}");
    }

    static void body(Hub h, String id, boolean mine, long ts, String text, String body) {
        var m = new JsonObject();
        m.addProperty("chat", FWD);
        m.addProperty("id", id);
        m.addProperty("fromMe", mine);
        m.addProperty("isGroup", false);
        m.addProperty("ts", ts);
        m.addProperty("type", "text");
        m.addProperty("text", text);
        m.addProperty("source", "live");
        m.addProperty("sender", mine ? "15550100009@s.whatsapp.net" : FWD);
        if (!mine) m.addProperty("pushName", "Forward test");
        var b = JsonParser.parseString(body).getAsJsonObject();
        m.add("body", b);
        if (b.has("imageMessage")) m.add("media", JsonParser.parseString("{\"kind\":\"image\",\"mimetype\":\"image/jpeg\",\"size\":2048,\"expired\":false}"));
        h.ingest.message(m);
    }

    static void run(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        SENT.clear();
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, FWD, 1180, 860);
        check(t + ": the message menu offers Forward…: " + menu(h, "See you at the station"), menu(h, "See you at the station").contains("Forward…"));
        focusBox(h);
        key(h, KeyCode.UP);
        check(t + ": Up in the empty write box goes to the messages, cursor on the last: " + cursor(h), listFocused(h) && cursor(h).startsWith("Share this"));
        key(h, KeyCode.UP);
        key(h, KeyCode.UP);
        check(t + ": the arrows move the cursor: " + cursor(h), cursor(h).startsWith("See you at the station"));
        ThemePreview.save(ChatShots.snap(h), "01-cursor-" + t);
        if (!dark) check("Menu key: the message's menu opens at the cursor", menuKey(h));
        hideMenus();
        key(h, KeyCode.SPACE);
        check(t + ": Space starts ticking with it, the bar takes the write box's place: " + count(h), ticking(h) && barShown(h) && count(h).equals("1 selected"));
        key(h, KeyCode.UP);
        key(h, KeyCode.SPACE);
        click(h, "Agenda");
        check(t + ": Space and a click tick more, in the order written: " + ticked(h), ticked(h).equals(List.of("*Agenda* for _today_: ~old~ new", "The map", "See you at the station")));
        check(t + ": ticks drawn, the deleted one cannot be ticked: " + ticks(h), ticks(h).contains("3 ticked") && ticks(h).contains("1 not tickable"));
        ThemePreview.save(ChatShots.snap(h), "02-ticked-" + t);
        key(h, KeyCode.ENTER);
        check(t + ": Enter opens Forward to", waitPicker(true));
        check(t + ": its title counts them: " + pick("fwd-head"), "Forward 3 messages to".equals(pick("fwd-head")));
        check(t + ": recent chats first, the cursor on the first: " + rows(), rows().startsWith("[Asha], Ravi, Forward test"));
        ThemePreview.save(snap(), "03-picker-" + t);
        type("rav");
        check(t + ": typing searches: " + rows(), rows().equals("[Ravi]"));
        press(KeyCode.DOWN);
        press(KeyCode.SPACE);
        check(t + ": Down into the list, Space ticks; the search is cleared for the next: " + pick("fwd-names") + " / " + pick("fwd-count") + " / " + rows(),
                "Ravi".equals(pick("fwd-names")) && "1 of 5".equals(pick("fwd-count")) && !rows().equals("[Ravi]"));
        type("mee");
        press(KeyCode.DOWN);
        press(KeyCode.SPACE);
        check(t + ": a second chat: " + pick("fwd-names"), "Ravi, Meera".equals(pick("fwd-names")) && "2 of 5".equals(pick("fwd-count")));
        ThemePreview.save(snap(), "04-two-picked-" + t);
        press(KeyCode.ENTER);
        for (var i = 0; i < 50 && SENT.size() < 6; i++) Thread.sleep(100);
        check(t + ": three messages to each of two chats, in order (" + SENT.size() + " sent)", SENT.size() == 6 && SENT.get(0).contains(person("15550100002")) && SENT.get(0).contains("*Agenda* for _today_: ~old~ new")
                && SENT.get(1).contains("imageMessage") && SENT.get(2).contains("See you at the station") && SENT.get(3).contains(person("15550100003")));
        check(t + ": the picture goes by its keys, nothing uploaded", SENT.get(1).contains("\"mediaKey\":\"AQID\"") && !SENT.get(1).endsWith(" path"));
        check(t + ": the status line says where: " + status(h), status(h).equals("forwarded to Ravi, Meera"));
        check(t + ": ticking ended", !ticking(h) && !barShown(h));
        check(t + ": all went, so the window closes by itself", waitPicker(false));
        ChatShots.close(h);
    }

    /** One that fails stays on screen with its reason; the rest go; nothing is tried again; Esc closes. */
    static void failures(Hub h) throws Exception {
        SENT.clear();
        ThemePreview.fx(() -> { Theme.preview(false, 8); return null; });
        ChatShots.open(h, FWD, 1180, 860);
        refuse = "See you at the station";
        forwardFromMenu(h, "See you at the station");
        click(h, "Agenda");
        check("menu Forward… starts ticking with that message: " + ticked(h), ticked(h).size() == 2 && ticking(h));
        key(h, KeyCode.ENTER);
        waitPicker(true);
        type("asha");
        press(KeyCode.DOWN);
        press(KeyCode.SPACE);
        delayMs = 900;
        press(KeyCode.ENTER);
        Thread.sleep(500);
        check("progress: the chat says how far it is: " + progress(), progress().stream().anyMatch(s -> s.startsWith("sending 1 of 2")));
        ThemePreview.save(snap(), "05-sending-light");
        for (var i = 0; i < 40 && progress().stream().noneMatch(s -> s.contains("forwarded")); i++) Thread.sleep(100);
        delayMs = 0;
        Thread.sleep(1500);
        check("failure: the window stays and says why: " + progress(), pickerOpen() && progress().stream().anyMatch(s -> s.contains("1 forwarded, 1 not"))
                && progress().stream().anyMatch(s -> s.contains("See you at the station") && s.contains("the server said no")));
        check("failure: the one that went went once, the failed one was not tried again: " + SENT.size(), SENT.size() == 1);
        check("failure: the status line says so: " + status(h), status(h).contains("1 of 2 NOT sent"));
        ThemePreview.save(snap(), "06-failure-light");
        press(KeyCode.ESCAPE);
        check("failure: Esc closes it", waitPicker(false));
        refuse = "\u0000";
        ChatShots.close(h);
    }

    /** Five chats at most; one for a message forwarded many times; Esc clears the search, then cancels, and ticking stays. */
    static void limits(Hub h) throws Exception {
        ChatShots.open(h, FWD, 1180, 860);
        forwardFromMenu(h, "See you at the station");
        key(h, KeyCode.ENTER);
        waitPicker(true);
        press(KeyCode.DOWN);
        for (var i = 0; i < 6; i++) { press(KeyCode.SPACE); press(KeyCode.DOWN); }
        check("limit: five at most, the sixth refused with the reason: " + pick("fwd-count") + " / " + pick("fwd-note"), "5 of 5".equals(pick("fwd-count")) && pick("fwd-note").contains("Up to 5 chats"));
        ThemePreview.save(snap(), "07-five-light");
        type("x");
        press(KeyCode.ESCAPE);
        check("Esc first clears the search", pickerOpen() && rows().contains("Ravi"));
        press(KeyCode.ESCAPE);
        check("then cancels; nothing sent, ticking stays for another go", waitPicker(false) && ticking(h));
        click(h, "Share this");
        key(h, KeyCode.ENTER);
        waitPicker(true);
        press(KeyCode.DOWN);
        press(KeyCode.SPACE);
        press(KeyCode.DOWN);
        press(KeyCode.SPACE);
        check("forwarded many times: one chat at a time: " + pick("fwd-count") + " / " + pick("fwd-note"), "1 of 1".equals(pick("fwd-count")) && pick("fwd-note").contains("one chat at a time"));
        press(KeyCode.ESCAPE);
        waitPicker(false);
        key(h, KeyCode.ESCAPE);
        check("Esc ends ticking and gives the write box back", !ticking(h) && !barShown(h) && chatsgate.whatsappfx.ui.chat.ComposeShots.focused(h));
        ChatShots.close(h);
    }

    /** A key on the chats window, through its own filters. */
    static void key(Hub h, KeyCode code) throws Exception {
        chatsgate.whatsappfx.ui.chat.ComposeShots.press(h, code, false, false);
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }
}
