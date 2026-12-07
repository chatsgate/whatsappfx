package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.scene.image.ImageView;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** PRP 0016: the emoji in colour and the emoji panel, read back from the window for the checks of EmojiPreview. */
public final class EmojiShots {

    private EmojiShots() {}

    static ChatWindow w(Hub h) { return ChatWindow.current(h); }

    /** How many emoji pictures the message with these words shows. */
    public static int pictures(Hub h, String words) throws Exception {
        return fx(() -> { var c = FormatShots.cell(h, words); return c == null ? -1 : (int) c.body.lookupAll("*").stream().filter(n -> n instanceof ImageView).count(); });
    }

    /** Emoji pictures in the chat list (the last lines). */
    public static int listPictures(Hub h) throws Exception {
        return fx(() -> (int) w(h).list.view.lookupAll("*").stream().filter(n -> n instanceof ImageView v && v.getParent() instanceof javafx.scene.text.TextFlow).count());
    }

    /** The smiley in the pill: its opacity and tooltip. */
    public static String button(Hub h) throws Exception {
        return fx(() -> {
            var pill = (javafx.scene.Parent) w(h).pane.node.lookup(".write-pill");
            var b = pill.getChildrenUnmodifiable().get(1);
            var tip = b.getProperties().values().stream().filter(v -> v instanceof javafx.scene.control.Tooltip).map(v -> ((javafx.scene.control.Tooltip) v).getText()).findFirst().orElse("");
            return b.getOpacity() + " " + tip;
        });
    }

    public static void clickButton(Hub h) throws Exception {
        fx(() -> { var pill = (javafx.scene.Parent) w(h).pane.node.lookup(".write-pill"); var b = pill.getChildrenUnmodifiable().get(1); b.getOnMouseClicked().handle(null); return null; });
        ChatShots.settle(h);
    }

    public static void clearSearch(Hub h) throws Exception { fx(() -> { w(h).pane.emoji.search.clear(); return null; }); ChatShots.settle(h); }

    public static boolean open(Hub h) throws Exception { return fx(() -> w(h).pane.emoji.isOpen()); }

    public static boolean searchFocused(Hub h) throws Exception { return fx(() -> w(h).pane.emoji.search.isFocused()); }

    /** How many emoji the panel shows, and the chosen one. */
    public static String grid(Hub h) throws Exception {
        return fx(() -> { var p = w(h).pane.emoji; return p.shown.size() + " " + (p.shown.isEmpty() ? "-" : p.shown.get(p.selected)) + " tab " + p.tab; });
    }
}
