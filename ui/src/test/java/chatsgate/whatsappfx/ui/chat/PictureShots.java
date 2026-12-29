package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** PRP 0019: Show pictures inside a chats window opened by {@link ChatShots}: its bar, the pictures as drawn, what was fetched. */
public final class PictureShots {

    private PictureShots() {}

    static ChatWindow w(Hub h) { return ChatWindow.current(h); }

    public static void source(Hub h, PicSource s) throws Exception { fx(() -> { w(h).pane.show.source(s); return null; }); }

    /** Windows opened from now on fetch from {@code s}. */
    public static void everywhere(PicSource s) { ShowPictures.SOURCE = d -> s; }

    /** The bar: shown, its words, its button, "Always" ticked, the progress shown. */
    public static List<Object> bar(Hub h) throws Exception {
        ChatShots.settle(h);
        return fx(() -> { var b = w(h).pane.show.bar; return List.of(b.node.isVisible(), b.text.getText(), b.action.getText(), b.always.isSelected(), b.progress.isVisible()); });
    }

    public static boolean running(Hub h) throws Exception { return fx(() -> w(h).pane.show.running()); }

    /** The bar's button and "Always" at their full width and inside the chat card (only the words may give way). */
    public static String barFits(Hub h) throws Exception {
        ChatShots.settle(h);
        return fx(() -> {
            var b = w(h).pane.show.bar;
            var card = w(h).pane.node.localToScene(w(h).pane.node.getLayoutBounds());
            var end = b.always.localToScene(b.always.getLayoutBounds()).getMaxX();
            var ok = b.action.getWidth() >= b.action.prefWidth(-1) - 0.5 && b.always.getWidth() >= b.always.prefWidth(-1) - 0.5 && end <= card.getMaxX();
            return (ok ? "fits" : "cut") + ": button " + b.action.getWidth() + "/" + b.action.prefWidth(-1) + ", always ends " + end + " in a card ending " + card.getMaxX();
        });
    }

    public static String status(Hub h) throws Exception { return fx(() -> w(h).status.getText()); }

    /** Waits (up to {@code seconds}) until nothing is being fetched. */
    public static boolean idle(Hub h, int seconds) throws Exception {
        for (var i = 0; i < seconds * 10 && running(h); i++) Thread.sleep(100);
        ChatShots.settle(h);
        return !running(h);
    }

    /** id to "file|state" for every message with an attachment, in order. */
    public static Map<String, String> pics(Hub h) throws Exception {
        return fx(() -> {
            var out = new LinkedHashMap<String, String>();
            for (var m : Albums.flat(w(h).pane.items)) if (m.pic() != null) out.put(m.id(), (m.pic().file() == null ? "-" : "file") + "|" + m.pic().state());
            return out;
        });
    }

    /** That message scrolled into view, then: the drawn image's width and height, the fit box, its mark (or ""), the play sign, the card. */
    public static List<Object> drawn(Hub h, String id) throws Exception {
        fx(() -> { var items = w(h).pane.items; for (var i = 0; i < items.size(); i++) if (id.equals(items.get(i).id())) { w(h).pane.end.look(); w(h).pane.view.scrollTo(Math.max(0, i - 1)); break; } return null; });
        ChatShots.settle(h);
        Thread.sleep(400);
        ChatShots.settle(h);
        return fx(() -> {
            var c = w(h).pane.view.lookupAll(".list-cell").stream().filter(n -> n instanceof MessageCell x && x.getItem() != null && id.equals(x.getItem().id()) && x.isVisible())
                    .map(n -> (MessageCell) n).findFirst().orElse(null);
            if (c == null) return List.of();
            var a = c.attach;
            var img = a.picView.getImage();
            return List.of(img == null ? 0.0 : img.getWidth(), img == null ? 0.0 : img.getHeight(), a.picView.getFitWidth(), a.picView.getFitHeight(),
                    a.mark.isVisible() ? a.mark.getText() : "", a.play.isVisible() && a.pic.isVisible(), a.card.isVisible() ? a.cardSub.getText() : "", img instanceof WritableImage ? "decoded" : "image");
        });
    }

    public static void older(Hub h) throws Exception { fx(() -> { w(h).pane.older(w(h).status::setText); return null; }); ChatShots.settle(h); }

    /** Ticks or unticks "Always in this chat" on the bar, as a click does. */
    public static void tickAlways(Hub h, boolean on) throws Exception {
        fx(() -> { var b = w(h).pane.show.bar.always; if (b.isSelected() != on) b.fire(); return null; });
        ChatShots.settle(h);
    }

    /** What "Always show pictures in this chat" in the chat's menu does. */
    public static void menuAlways(Hub h, boolean on) throws Exception { fx(() -> { w(h).pane.show.always(on); return null; }); ChatShots.settle(h); }

    public static Path alwaysFile(Hub h) throws Exception { return fx(() -> w(h).pane.show.always.file); }

    public static void scrollEnd(Hub h) throws Exception { fx(() -> { w(h).pane.view.scrollTo(w(h).pane.items.size() - 1); return null; }); ChatShots.settle(h); }

    /** The chat card (header, bar, messages, write box) cut out of the window. */
    public static Image card(Hub h) throws Exception {
        var all = ChatShots.snap(h);
        return fx(() -> {
            var n = w(h).pane.node;
            var b = n.localToScene(n.getLayoutBounds());
            return new WritableImage(all.getPixelReader(), (int) b.getMinX(), (int) b.getMinY(), (int) Math.min(b.getWidth(), all.getWidth() - b.getMinX()), (int) Math.min(b.getHeight(), all.getHeight() - b.getMinY()));
        });
    }
}
