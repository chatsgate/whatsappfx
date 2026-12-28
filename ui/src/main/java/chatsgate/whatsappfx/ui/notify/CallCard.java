package chatsgate.whatsappfx.ui.notify;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.util.Duration;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Calls;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.call.CallEngines;
import chatsgate.whatsappfx.ui.Sound;
import chatsgate.whatsappfx.ui.call.CallWindow;
import chatsgate.whatsappfx.ui.chat.ChatWindow;

import java.util.List;

/**
 * An incoming call. It rings until the call ends, is answered or declined anywhere, or the person acts here. With calls on
 * (setting {@code calls = "live"}) a one-to-one voice call can be answered here (F7, armed after two seconds); otherwise the
 * card offers what WhatsApp's phone app offers instead: decline with a quick reply (F1-F3, or typed), decline (F4), silence
 * (F6), open the chat (F5). Once the call ends unanswered it becomes a missed-call card that stays until closed, and replies
 * still go.
 */
final class CallCard extends Card {

    static final List<String> QUICK = List.of(
            "I'll call you right back.",
            "Can't talk now, I'll call you later.",
            "Please send me a message.");
    static final double RING_MAX_S = 60;
    static final int ARM_S = 2;

    final String callId, name;
    Sound.Ring ring;
    boolean ended, declining, answering, armed;

    CallCard(Hub hub, String chat, String callId, String name, boolean video) {
        super(hub, "call:" + callId, chat, 0);
        this.callId = callId;
        this.name = name;
        node.getStyleClass().add("call");
        title.setText(name);
        title.setGraphic(chatsgate.whatsappfx.ui.chat.Icons.of("call", 14, "card-ink"));
        title.setGraphicTextGap(8);
        text.setText("Incoming WhatsApp " + (video ? "video " : "") + "call. Pick up on your phone, or reply from here.");
        var group = chat != null && chat.endsWith("@g.us");
        reply.setPromptText("Decline with a message, Enter sends");
        if (!group) for (int i = 0; i < QUICK.size(); i++) { // a quick reply to a group call would go to the whole group
            var t = QUICK.get(i);
            action(KeyCode.valueOf("F" + (i + 1)), t, "green", () -> answer(t));
        }
        action(KeyCode.F4, "Decline", "red", () -> answer(null));
        action(KeyCode.F5, "Open chat", "blue", () -> ChatWindow.show(hub, chat));
        action(KeyCode.F6, "Silence", "grey", this::silence);
        var here = chat != null && CallEngines.of(hub).canAnswer();
        if (here && !video && !group) offerAnswer();
        else if (here) text.setText("Incoming WhatsApp " + (group ? "group " : "") + (video ? "video " : "") + "call. Answer it on your phone: this " + chatsgate.whatsappfx.wire.Os.DEVICE + " answers one-to-one voice calls only.");
        ring = Sound.ring();
        var stop = new PauseTransition(Duration.seconds(RING_MAX_S));
        stop.setOnFinished(e -> silence());
        stop.play();
    }

    @Override
    boolean important() {
        return !ended;
    }

    @Override
    void send(String text) {
        answer(text);
    }

    /**
     * Declines the ringing call and sends {@code message} if given.
     * After the call has ended there is nothing to decline, and the message just goes.
     */
    void answer(String message) {
        if (declining || sending) return;
        hub.app.allow("decline a call");
        silence();
        if (ended) { if (message != null) super.send(message); return; }
        declining = true;
        status.setText("Declining…");
        Thread.ofVirtual().start(() -> {
            String err = null;
            try {
                if (chat == null) throw new IllegalStateException("test card: there is no real call to decline");
                Calls.reject(hub, chat, callId);
            } catch (Exception e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
                Log.warn("call decline from a notification failed: " + err);
            }
            var failed = err;
            Platform.runLater(() -> {
                declining = false;
                if (failed == null) ended("declined");
                status.setText(failed == null ? "Declined." : "Not declined: " + failed);
                if (message != null) super.send(message);
                else if (failed == null) sent(null);
            });
        });
    }

    /**
     * F7 answers here. Answering opens the microphone and this card arrives uninvited while the person may be typing elsewhere, so
     * the chip stays dead for the first {@link #ARM_S} seconds, counting down, as an approval window does.
     */
    void offerAnswer() {
        text.setText("Incoming WhatsApp call. " + Keys.say("F7 answers", "Answer") + " on this " + chatsgate.whatsappfx.wire.Os.DEVICE + " (use headphones), or pick up on your phone.");
        action(KeyCode.F7, "Answer", "green", this::answerHere);
        var chip = (Button) chips.getChildren().getLast();
        chip.setDisable(true);
        var arming = new Timeline();
        for (var left = ARM_S; left >= 0; left--) {
            var n = left;
            arming.getKeyFrames().add(new KeyFrame(Duration.seconds(ARM_S - n), e -> {
                chip.setText("Answer" + (n > 0 ? " (" + n + ")" : ""));
                if (n == 0) { armed = true; chip.setDisable(false); }
            }));
        }
        arming.play();
    }

    void answerHere() {
        if (!armed || ended || answering || declining) return;
        hub.app.allow("answer a call");
        silence();
        answering = true;
        status.setText("Answering…");
        Thread.ofVirtual().start(() -> {
            try {
                var s = CallEngines.of(hub).answer(chat, callId, false);
                Platform.runLater(() -> { dismiss(); CallWindow.show(hub, name, s); });
            } catch (Exception e) {
                var err = e.getMessage() == null ? e.toString() : e.getMessage();
                Log.warn("call answer from a notification failed: " + err);
                Platform.runLater(() -> { answering = false; status.setText("Not answered: " + err); });
            }
        });
    }

    void silence() {
        if (ring != null) ring.stop();
        ring = null;
    }

    /** FX thread: the call was answered, declined or ended somewhere (this PC, the phone, the caller). */
    void ended(String state) {
        silence();
        if (ended) return;
        ended = true;
        Sound.play("call-end");
        var answered = "accept".equals(state);
        var declined = "declined".equals(state) || "reject".equals(state); // a reject row is now a person's Decline on another device (a busy device's is "devreject")
        title.setText((answered ? "Answered: " : declined ? "Declined: " : "Missed call: ") + name);
        text.setText(answered ? "The call was picked up on another device." : "You can still send a message from here.");
        chips.getChildren().removeIf(n -> n instanceof Button b && (b.getUserData() == KeyCode.F4 || b.getUserData() == KeyCode.F6 || b.getUserData() == KeyCode.F7));
        armed = false;
        actions.remove(KeyCode.F7);
        actions.remove(KeyCode.F4);
        actions.remove(KeyCode.F6);
        reply.setPromptText("Type a message, Enter sends");
        // Every ended call card leaves by itself (it used to be only the "answered elsewhere" one, so missed and declined cards stayed on screen for ever).
        linger(answered || declined ? 8 : 30);
        Cards.place();
    }

    @Override
    void closed() {
        super.closed();
        silence();
    }
}
