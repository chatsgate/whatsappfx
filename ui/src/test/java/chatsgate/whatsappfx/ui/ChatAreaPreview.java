package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.application.Platform;
import javafx.scene.image.Image;
import littlejlib.vertbar.VertBar;

import javax.imageio.ImageIO;

import module java.base;

/**
 * PRP 0011: the chat area over made-up conversations ({@link PreviewChats}) in a scratch home, light and dark, saved as pictures, with
 * checks on what the window holds: reactions on their message and no emoji rows, the edit applied and marked, the delete, one row per
 * call, the quote, the tails on the first of each run. Headless, run like {@link ThemePreview}.
 */
public final class ChatAreaPreview {

    static final List<String> FAILED = new CopyOnWriteArrayList<>();
    static Path out;

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/chat-area-preview"));
        var accounts = PreviewData.open();
        var personal = accounts.all().get(0);
        PreviewChats.add(personal);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        try {
            for (var dark : new boolean[]{false, true}) shots(personal, dark);
        } catch (Exception e) {
            e.printStackTrace();
            FAILED.add("stopped by " + e);
        }
        System.out.println(FAILED.isEmpty() ? "ALL PASSED, pictures in " + out.toAbsolutePath() : "FAILED: " + FAILED);
        Platform.exit();
        System.exit(FAILED.isEmpty() ? 0 : 1);
    }

    static void shots(Hub h, boolean dark) throws Exception {
        var t = dark ? "dark" : "light";
        ThemePreview.fx(() -> { Theme.preview(dark, 8); return null; });
        ChatShots.open(h, PreviewChats.TRIP, 1180, 860);
        var items = ChatShots.items(h);
        check(t + ": no reaction is a row of its own", items.stream().noneMatch(m -> List.of("👍", "❤️").contains(m.get("text"))));
        check(t + ": two reactions on the reply", "[👍, ❤️]".equals(String.valueOf(find(items, "t6").get("reactions"))));
        check(t + ": the edit replaced the text", "Bring a warm jacket, it gets cold up there".equals(find(items, "t7").get("text")) && Boolean.TRUE.equals(find(items, "t7").get("edited")));
        check(t + ": the deleted message says so", Boolean.TRUE.equals(find(items, "t9").get("deleted")) && "This message was deleted".equals(find(items, "t9").get("text")));
        check(t + ": no edit or delete rows", items.stream().noneMatch(m -> List.of("t8", "t10").contains(m.get("id"))));
        check(t + ": the reply quotes Meera (her own name, with the tilde)", "~Meera".equals(find(items, "t6").get("quoteWho")));
        check(t + ": forwarded", Integer.valueOf(1).equals(find(items, "t12").get("forwarded")));
        check(t + ": a tail on the first of each run only", ChatShots.visible(h, ".tail-in") + ChatShots.visible(h, ".tail-out") == ChatShots.firsts(h));
        check(t + ": reaction pills drawn under their messages", ChatShots.visible(h, ".reaction-pill") >= 1);
        var picked = ChatShots.dragSelect(h);
        System.out.println("selected: [" + picked.get(0) + "] of [" + picked.get(2) + "]");
        check(t + ": a drag selects the first words, tinted", !picked.get(0).isEmpty() && picked.get(2).startsWith(picked.get(0).substring(0, Math.min(3, picked.get(0).length()))) && !"0".equals(picked.get(1)));
        save(ChatShots.snap(h), "01-group-selected-" + t);
        save(ChatShots.snap(h), "01-group-" + t);
        var found = ChatShots.find(h, "clock tower", 0);
        System.out.println("find: " + found);
        check(t + ": Shift+F2 opens the find bar, two matches, the newest outlined", "true".equals(found.get(0)) && "1 of 2".equals(found.get(1)) && "t6".equals(found.get(2)));
        save(ChatShots.snap(h), "01-group-find-" + t);
        found = ChatShots.find(h, "clock tower", 1);
        check(t + ": Enter goes to the older match", "2 of 2".equals(found.get(1)) && "t4".equals(found.get(2)));
        found = ChatShots.find(h, "no such words here", 0);
        check(t + ": no match says so", "no match".equals(found.get(1)) && "null".equals(found.get(2)));
        ChatShots.closeFind(h);
        ChatShots.open(h, PreviewData.person("15550100001"), 1180, 860);
        items = ChatShots.items(h);
        check(t + ": one row per call", items.stream().filter(m -> String.valueOf(m.get("id")).startsWith("call-")).count() == 2);
        check(t + ": the missed call", "Missed voice call".equals(find(items, "call-C0FFEE01").get("text")));
        check(t + ": the answered call and its length", String.valueOf(find(items, "call-C0FFEE02").get("text")).contains("4:12 min"));
        save(ChatShots.snap(h), "02-calls-" + t);
        ChatShots.close(h);
        callsSettings(h, t);
    }

    /** Settings, Calls and transcription, keys looked for in a scratch folder with no key in it (never the real keys folder). */
    static void callsSettings(Hub h, String t) throws Exception {
        h.config.transcriptionKeysFolder(out.resolve("no-keys").toString());
        ThemePreview.fx(() -> { SettingsWindow.show(h); var w = SettingsWindow.window(h); w.stage.setWidth(980); w.stage.setHeight(760); w.choose(SettingsWindow.Section.CALLS); return null; });
        Thread.sleep(300);
        var keys = ThemePreview.fx(() -> SettingsWindow.window(h).acts.stream().map(a -> a.key() + " " + a.label()).toList());
        check(t + ": the section's keys", keys.containsAll(List.of("F2 Calls on/off", "F3 Transcription: off / live / after", "F8 Test keys", "F9 Manage keys…")));
        check(t + ": no hand-editing route left beside the key manager", keys.stream().noneMatch(k -> k.contains("Open keys folder")));
        check(t + ": no add-key field (speechfx's key manager adds keys)", keys.stream().noneMatch(k -> k.toLowerCase(Locale.ROOT).contains("add")));
        save(ThemePreview.fx(() -> { var r = SettingsWindow.window(h).stage.getScene(); r.getRoot().applyCss(); r.getRoot().layout(); return r.snapshot(null); }), "03-settings-calls-" + t);
        ThemePreview.fx(() -> { SettingsWindow.window(h).stage.hide(); return null; });
    }

    static Map<String, Object> find(List<Map<String, Object>> items, String id) {
        return items.stream().filter(m -> id.equals(m.get("id"))).findFirst().orElse(Map.of());
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) FAILED.add(what);
    }

    static void save(Image img, String name) throws Exception {
        ImageIO.write(ThemePreview.buffered(img), "png", out.resolve(name + ".png").toFile());
    }
}
