package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.chat.ChatShots;
import chatsgate.whatsappfx.ui.chat.FakePics;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import littlejlib.vertbar.VertBar;

import module java.base;

import static chatsgate.whatsappfx.ui.PicturesData.*;
import static chatsgate.whatsappfx.ui.chat.OpenShots.*;
import static chatsgate.whatsappfx.ui.chat.PictureShots.*;

/** PRP 001S over the made-up chats of {@link PicturesData}: no connector, nothing is opened outside the app. Run like {@link PicturesPreview}. */
public final class OpenPreview {

    public static void main(String[] args) throws Exception {
        VertBar.prepare();
        ThemePreview.out = Files.createDirectories(Path.of(args.length > 0 ? args[0] : "target/open-preview"));
        var accounts = PreviewData.open();
        var h = accounts.all().get(0);
        add(h);
        var up = new CountDownLatch(1);
        Platform.startup(up::countDown);
        up.await();
        Platform.setImplicitExit(false);
        ThemePreview.fx(() -> { App.fonts(); return null; });
        everywhere(new FakePics(chatsgate.whatsappfx.wire.Paths2.home().resolve("fake-media")));
        try {
            run(h);
        } catch (Exception e) {
            e.printStackTrace();
            PicturesPreview.FAILED.add("stopped by " + e);
        }
        var failed = PicturesPreview.FAILED;
        System.out.println(failed.isEmpty() ? "ALL PASSED" : "FAILED: " + failed);
        Platform.exit();
        System.exit(failed.isEmpty() ? 0 : 1);
    }

    static void run(Hub h) throws Exception {
        ChatShots.open(h, PHOTOS, 1180, 900);
        source(h, new FakePics(chatsgate.whatsappfx.wire.Paths2.home().resolve("fake-media")));
        var menu = menu(h, "a2");
        check("a photo's menu has Open and Open with " + menu, menu.get(0).equals("Open  (O)") && menu.get(1).startsWith("Open with["));
        var text = menu(h, "p1");
        check("a text's menu has neither " + text, text.get(0).equals("Copy text"));
        open(h, "a2");
        for (var i = 0; i < 100 && !viewer().endsWith("|true"); i++) Thread.sleep(100);
        check("a photo opens inside the app, with its file: " + viewer(), viewer().startsWith("2 of ") && viewer().endsWith("|true"));
        viewerKey(KeyCode.RIGHT);
        check("Right goes on " + viewer(), viewer().startsWith("3 of "));
        viewerKey(KeyCode.LEFT);
        viewerKey(KeyCode.LEFT);
        check("Left goes back " + viewer(), viewer().startsWith("1 of "));
        ThemePreview.save(viewerShot(), "viewer");
        viewerKey(KeyCode.ESCAPE);
        check("Esc closes " + viewer(), "closed".equals(viewer()));
        ChatShots.close(h);
        albums(h);
    }

    /** PRP 0020: six photos without captions are one tile grid; the viewer reaches all six; Space ticks them all. */
    static void albums(Hub h) throws Exception {
        ChatShots.open(h, SLOW, 1180, 900);
        source(h, new FakePics(chatsgate.whatsappfx.wire.Paths2.home().resolve("fake-media")));
        var rows = rows(h);
        check("six photos are one row " + rows, rows.equals(List.of("o0", "slow1x6")));
        ThemePreview.save(card(h), "album");
        check("its tiles " + tiles(h), tiles(h) == 4);
        var menu = menu(h, "slow1");
        check("the album's menu has no delete " + menu, menu.stream().noneMatch(s -> s.startsWith("Delete")));
        open(h, "slow1");
        check("the viewer starts at the first of six " + viewer(), viewer().startsWith("1 of 6"));
        viewerKey(KeyCode.ESCAPE);
        check("Space ticks all six: " + tickRow(h, "slow1"), "6 selected".equals(tickRow(h, "slow1")));
        ChatShots.close(h);
    }

    static void check(String what, boolean ok) { PicturesPreview.check(what, ok); }
}
