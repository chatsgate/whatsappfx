package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.forward.Ports;
import com.google.gson.JsonObject;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.image.Image;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/**
 * Forwarding (PRP 001A) in a chats window opened by {@link ChatShots}: the cursor and the ticks, the bar, the "Forward to" window,
 * keys sent to either, pictures; and a fake connector in place of the real one, so nothing reaches WhatsApp.
 */
public final class ForwardShots {

    /** What the fake connector was asked: the target chat and the body of each forward, in order. */
    public static final List<String> SENT = new CopyOnWriteArrayList<>();
    /** A forward whose body holds this text is refused by the fake connector. */
    public static volatile String refuse = "\u0000";
    /** How long the fake takes per message, to catch the progress on screen. */
    public static volatile long delayMs;

    private ForwardShots() {}

    /** Every number's forwards go to the fake from now on. */
    public static void fake() {
        ForwardRun.ports = h -> new Ports() {
            @Override public JsonObject call(String cmd, Map<String, Object> args, long timeout) throws Exception {
                if (delayMs > 0) Thread.sleep(delayMs);
                var r = new JsonObject();
                var body = String.valueOf(args.get("body"));
                if (body.contains(refuse)) { r.addProperty("ok", false); r.addProperty("error", "the server said no (fake)"); return r; }
                SENT.add(cmd + " " + args.get("chat") + " " + body + (args.containsKey("path") ? " path" : ""));
                r.addProperty("ok", true);
                var res = new JsonObject();
                res.addProperty("id", "FWD" + SENT.size());
                r.add("result", res);
                return r;
            }
            @Override public Path fetch(String chat, String id) { throw new IllegalStateException("expired: media no longer on WhatsApp servers"); }
        };
    }

    static ChatWindow w(Hub h) { return ChatWindow.current(h); }

    public static List<String> menu(Hub h, String words) throws Exception {
        return fx(() -> MessageMenu.of(w(h), DeleteShots.msg(h, words)).getItems().stream().map(i -> i.getText()).filter(Objects::nonNull).toList());
    }

    /** The menu's Forward… on that message. */
    public static void forwardFromMenu(Hub h, String words) throws Exception {
        fx(() -> { MessageMenu.of(w(h), DeleteShots.msg(h, words)).getItems().stream().filter(i -> "Forward…".equals(i.getText())).findFirst().orElseThrow().fire(); return null; });
        ChatShots.settle(h);
    }

    public static boolean listFocused(Hub h) throws Exception { return fx(() -> w(h).pane.view.isFocused()); }

    public static boolean ticking(Hub h) throws Exception { return fx(() -> w(h).pane.select.on); }

    public static boolean barShown(Hub h) throws Exception { return fx(() -> w(h).pane.select.bar.isVisible() && !w(h).pane.node.lookup(".write-area").isVisible()); }

    public static String count(Hub h) throws Exception { return fx(() -> w(h).pane.select.count.getText()); }

    /** The words of the message under the cursor. */
    public static String cursor(Hub h) throws Exception { return fx(() -> { var m = w(h).pane.select.current(); return m == null ? null : People.plain(m.text()); }); }

    /** The words of every ticked message, in order. */
    public static List<String> ticked(Hub h) throws Exception { return fx(() -> w(h).pane.select.chosen().stream().map(m -> People.plain(m.text())).toList()); }

    /** How many ticks are drawn on screen, and how many of them are ticked. */
    public static String ticks(Hub h) throws Exception {
        ChatShots.settle(h);
        return fx(() -> {
            var all = w(h).pane.view.lookupAll(".msg-tick").stream().filter(ChatShots::shown).filter(n -> n.isVisible()).toList();
            return all.size() + " drawn, " + all.stream().filter(n -> ((javafx.scene.control.CheckBox) n).isSelected()).count() + " ticked, "
                    + all.stream().filter(javafx.scene.Node::isDisabled).count() + " not tickable";
        });
    }

    /** A click on the message holding these words. */
    public static void click(Hub h, String words) throws Exception {
        fx(() -> {
            var cell = w(h).pane.view.lookupAll(".list-cell").stream().filter(n -> n instanceof MessageCell c && c.getItem() != null && c.getItem().text() != null
                    && c.getItem().text().contains(words)).findFirst().orElseThrow();
            Event.fireEvent(((MessageCell) cell).bubble, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, true, false, false, null));
            return null;
        });
        ChatShots.settle(h);
    }

    /** The Menu key on the message list: its keyboard context-menu request. */
    public static boolean menuKey(Hub h) throws Exception {
        fx(() -> { var v = w(h).pane.view; Event.fireEvent(v, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 5, 5, 5, 5, true, null)); return null; });
        ChatShots.settle(h);
        return fx(() -> Window.getWindows().stream().anyMatch(x -> x instanceof javafx.scene.control.ContextMenu c && c.isShowing()));
    }

    public static void hideMenus() throws Exception {
        fx(() -> { Window.getWindows().stream().filter(x -> x instanceof javafx.scene.control.ContextMenu).toList().forEach(Window::hide); return null; });
    }

    // ---- the "Forward to" window

    static Scene picker() {
        return Window.getWindows().stream().filter(x -> x.isShowing() && x.getScene() != null && x.getScene().getRoot().lookup(".fwd-root") != null)
                .map(Window::getScene).findFirst().orElse(null);
    }

    /** What the window's bar says. */
    public static String title() throws Exception {
        return fx(() -> picker() != null && picker().getWindow() instanceof javafx.stage.Stage s ? s.getTitle() : null);
    }

    public static boolean pickerOpen() throws Exception {
        return fx(() -> picker() != null);
    }

    /** Waits (up to five seconds) for the window to open or to close. */
    public static boolean waitPicker(boolean open) throws Exception {
        for (var i = 0; i < 50 && pickerOpen() != open; i++) Thread.sleep(100);
        return pickerOpen() == open;
    }

    public static String pick(String styleClass) throws Exception {
        return fx(() -> { var n = picker() == null ? null : picker().getRoot().lookup("." + styleClass); return n instanceof Label l ? l.getText() : null; });
    }

    /** The names of the chats the list shows now, and the one under the cursor (in brackets). */
    @SuppressWarnings("unchecked")
    public static String rows() throws Exception {
        return fx(() -> {
            var v = (ListView<ChatRow>) picker().getRoot().lookup(".fwd-list");
            var at = v.getSelectionModel().getSelectedItem();
            return String.join(", ", v.getItems().stream().map(r -> r == at ? "[" + r.name + "]" : r.name).toList());
        });
    }

    /** The texts of the progress and failure lines, once it is sending. */
    public static List<String> progress() throws Exception {
        return fx(() -> picker() == null ? List.of() : picker().getRoot().lookupAll(".label").stream().filter(n -> n.getStyleClass().contains("fwd-state") || n.getStyleClass().contains("fwd-fail"))
                .map(n -> ((Label) n).getText()).toList());
    }

    public static void press(KeyCode code) throws Exception {
        fx(() -> { var s = picker(); Event.fireEvent(s.getFocusOwner() == null ? s.getRoot() : s.getFocusOwner(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)); return null; });
        Thread.sleep(150);
    }

    public static void type(String text) throws Exception {
        fx(() -> {
            var s = picker();
            for (var cp : text.codePoints().toArray()) Event.fireEvent(s.getFocusOwner(), new KeyEvent(KeyEvent.KEY_TYPED, Character.toString(cp), "", KeyCode.UNDEFINED, false, false, false, false));
            return null;
        });
        Thread.sleep(150);
    }

    public static Image snap() throws Exception {
        Thread.sleep(200);
        return fx(() -> { var s = picker(); s.getRoot().applyCss(); s.getRoot().layout(); return s.snapshot(null); });
    }

    public static boolean statusHas(Hub h, String words) throws Exception { return fx(() -> w(h).status.getText().contains(words)); }

    public static String status(Hub h) throws Exception { return fx(() -> w(h).status.getText()); }
}
