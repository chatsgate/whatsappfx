package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.voice.FakeMic;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.shape.Rectangle;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/**
 * The voice message of PRP 0017 in a chats window opened by {@link ChatShots}. {@link #fake} puts a MADE-UP microphone and a stand-in
 * send in before anything is recorded, so the real microphone is never opened and nothing is sent; {@link #realSend} puts the real send
 * back (with no connector running it must fail and keep the recording).
 */
public final class VoiceShots {

    /** What the stand-in send was given. */
    public record Sent(String jid, String quoteId, boolean fileThere, int seconds, int bars, long millis) {}

    public static final List<Sent> SENT = new CopyOnWriteArrayList<>();
    public static final List<FakeMic> MICS = new CopyOnWriteArrayList<>();
    /** When set, the stand-in send fails with it. */
    public static volatile String failWith;

    private VoiceShots() {}

    static ChatWindow w(Hub h) { return ChatWindow.current(h); }

    static VoiceMessage v(Hub h) { return w(h).voice; }

    public static void fake(Hub h) throws Exception {
        fx(() -> {
            v(h).mic = () -> { var m = new FakeMic(0.4); MICS.add(m); return m; };
            v(h).sender = (jid, note, quote) -> {
                if (failWith != null) throw new IllegalStateException(failWith);
                SENT.add(new Sent(jid, quote, Files.exists(note.file()), note.seconds(), note.waveform().length, note.millis()));
            };
            return null;
        });
    }

    public static void realSend(Hub h) throws Exception { fx(() -> { v(h).sender = w(h).data::sendVoice; return null; }); }

    public static boolean active(Hub h) throws Exception { return fx(() -> v(h).active()); }

    static Node action(Hub h) { return w(h).pane.pill.getChildren().getLast(); }

    public static boolean micShown(Hub h) throws Exception { return fx(() -> ((javafx.scene.Parent) action(h)).getChildrenUnmodifiable().get(0).isVisible()); }

    public static boolean sendShown(Hub h) throws Exception { return fx(() -> ((javafx.scene.Parent) action(h)).getChildrenUnmodifiable().get(1).isVisible()); }

    public static String micTip(Hub h) throws Exception {
        return fx(() -> {
            var mic = ((javafx.scene.Parent) action(h)).getChildrenUnmodifiable().get(0);
            var tip = (javafx.scene.control.Tooltip) mic.getProperties().get("javafx.scene.control.Tooltip");
            return tip == null ? "" : tip.getText();
        });
    }

    public static boolean barShown(Hub h) throws Exception { return fx(() -> w(h).pane.voiceBar.node.isVisible()); }

    public static boolean boxShown(Hub h) throws Exception { return fx(() -> w(h).pane.compose.node().isVisible()); }

    public static boolean toolsOff(Hub h) throws Exception { return fx(() -> w(h).pane.compose.tools() != null && w(h).pane.compose.tools().isDisabled()); }

    public static String time(Hub h) throws Exception { return fx(() -> w(h).pane.voiceBar.time.getText()); }

    public static String hint(Hub h) throws Exception { return fx(() -> w(h).pane.voiceBar.hint.getText()); }

    public static double level(Hub h) throws Exception { return fx(() -> Arrays.stream(w(h).pane.voiceBar.bars).mapToDouble(Rectangle::getHeight).max().orElse(0)); }

    public static String status(Hub h) throws Exception { return fx(() -> w(h).status.getText()); }

    public static boolean dictating(Hub h) throws Exception { return fx(() -> w(h).pane.compose.busy()); }

    /** The recording's file, while there is one. */
    public static Path file(Hub h) throws Exception { return fx(() -> v(h).rec != null ? v(h).rec.file() : v(h).held != null ? v(h).held.file() : null); }

    /** Starts a reply to the message holding {@code words}; returns its id. */
    public static String reply(Hub h, String words) throws Exception {
        return fx(() -> {
            var m = w(h).pane.items.stream().filter(x -> x.text() != null && x.text().contains(words)).findFirst().orElseThrow();
            w(h).startReply(m);
            return m.id();
        });
    }

    public static boolean replying(Hub h) throws Exception { return fx(() -> w(h).replyTo != null); }

    public static void attach(Hub h, Path file) throws Exception { fx(() -> { w(h).attach(List.of(file)); return null; }); ChatShots.settle(h); }

    public static void dropAttachment(Hub h) throws Exception { fx(() -> { w(h).cancelAttach(); return null; }); ChatShots.settle(h); }

    /**
     * Makes the writer's "Stop dictation" button look as it does while dictation runs (enabled), without starting dictation (that would
     * open the microphone); false when the button is not found.
     */
    public static boolean dictationLooksOn(Hub h, boolean on) throws Exception {
        var found = fx(() -> w(h).pane.compose.tools().lookupAll(".button").stream()
                .filter(n -> n instanceof javafx.scene.control.Button b && b.getTooltip() != null && "Stop dictation".equals(b.getTooltip().getText()))
                .peek(n -> n.setDisable(!on)).count() == 1);
        ChatShots.settle(h);
        return found;
    }

    public static void openChat(Hub h, String jid) throws Exception { fx(() -> { w(h).list.select(jid); return null; }); ChatShots.settle(h); }

    /** A mouse click on the pill's microphone, or on its send arrow. */
    public static void click(Hub h, boolean mic) throws Exception {
        fx(() -> {
            var n = ((javafx.scene.Parent) action(h)).getChildrenUnmodifiable().get(mic ? 0 : 1);
            Event.fireEvent(n, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, true, false, false, null));
            return null;
        });
        ChatShots.settle(h);
    }
}
