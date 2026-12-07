package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.PcmPort;
import chatsgate.whatsappfx.daemon.call.VoiceMic;
import chatsgate.whatsappfx.ui.voice.VoiceNote;
import chatsgate.whatsappfx.ui.voice.VoiceRecorder;
import chatsgate.whatsappfx.wire.Paths2;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.util.Duration;

import module java.base;

/**
 * WhatsApp's voice message (PRP 0017), from the microphone at the right end of the write pill or Shift+F3. The microphone opens only
 * then; the pill shows a red dot, the time and the level ({@link VoiceBar}). Enter or the send arrow sends it to the chat that was open
 * when it began, as a reply when a message was being answered; Esc or the bin deletes it. Under a second is not sent. At 15 minutes it
 * stops and waits for Enter or Esc. A send that fails keeps the recording on the pill: Enter tries again, Esc deletes it. The file is in
 * run/voice only until it is sent or deleted. FX thread.
 */
final class VoiceMessage {

    static final long MAX_MILLIS = 15 * 60_000, MIN_MILLIS = 1000;

    interface Sender {
        void send(String jid, VoiceNote note, String quoteId) throws Exception;
    }

    final ChatWindow w;
    final VoiceBar bar;
    /** The microphone; a test puts a made-up one here. */
    Callable<PcmPort> mic;
    /** Where it goes; a test puts a stand-in here, so nothing is sent. */
    Sender sender;
    VoiceRecorder rec;
    VoiceNote held;
    String jid, quoteId;
    Timeline tick;
    boolean sending;

    VoiceMessage(ChatWindow w) {
        this.w = w;
        bar = w.pane.voiceBar;
        mic = () -> VoiceMic.open(w.hub.config.callMicrophone());
        sender = w.data::sendVoice;
        bar.bin.setOnMouseClicked(e -> cancel());
    }

    boolean active() { return w.pane.voiceOn.get(); }

    /** The microphone button and Shift+F3: recording starts, unless something else holds the pill. */
    void start() {
        if (active()) { w.status.setText("Recording: Enter sends, Esc deletes"); return; }
        var p = w.pane;
        var why = p.jid == null ? "Choose a chat first" : w.editing != null ? "Finish or cancel the edit first (Esc)"
                : p.compose.busy() ? "Dictation is on: Esc stops it first" : p.attach.pending() ? "Files are waiting: Enter sends them, Esc drops them" : null;
        if (why != null) { w.status.setText(why); return; }
        try {
            rec = VoiceRecorder.start(mic, Paths2.home().resolve("run").resolve("voice"), MAX_MILLIS);
        } catch (IOException e) {
            w.status.setText("No voice message: " + e.getMessage());
            return;
        }
        jid = p.jid;
        quoteId = null;
        held = null;
        shown(true);
        bar.recording(0, 0);
        w.status.setText("Recording a voice message…");
        tick = new Timeline(new KeyFrame(Duration.millis(100), e -> tick()));
        tick.setCycleCount(Animation.INDEFINITE);
        tick.play();
    }

    void tick() {
        if (rec == null) return;
        var failed = rec.failure();
        if (failed != null) { end(); w.status.setText("No voice message: " + failed); return; }
        if (!jid.equals(w.pane.jid)) { cancel("Voice message deleted: another chat was opened"); return; }
        if (rec.full()) { hold("Stopped at 15 minutes  ·  Enter sends  ·  Esc deletes"); return; }
        bar.recording(rec.millis(), rec.level());
    }

    /** Enter and the send arrow. */
    void send() {
        if (sending) return;
        if (held == null) {
            stopTick();
            try {
                held = rec.stop();
            } catch (IOException e) {
                end();
                w.status.setText("No voice message: " + e.getMessage());
                return;
            }
            rec = null;
            if (held.millis() < MIN_MILLIS) { end(); w.status.setText("Too short to send (under a second): nothing was sent"); return; }
            quoteId = w.replyTo == null ? null : w.replyTo.id();
            if (w.replyTo != null) w.cancelContext();
        }
        var note = held;
        var to = jid;
        var quote = quoteId;
        sending = true;
        bar.held(note.millis(), "Sending…");
        w.status.setText("sending a voice message…");
        w.data.io.submit(() -> {
            String err = null;
            try {
                sender.send(to, note, quote);
            } catch (Exception ex) {
                err = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                Log.warn("voice message not sent: " + err);
            }
            var failed = err;
            Platform.runLater(() -> sent(failed));
        });
    }

    void sent(String failed) {
        sending = false;
        if (held == null) return;
        if (failed != null) {
            bar.held(held.millis(), "NOT sent: " + failed + "  ·  Enter tries again  ·  Esc deletes");
            w.status.setText("Voice message NOT sent: " + failed);
            return;
        }
        end();
        w.status.setText("voice message sent");
        CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS)
                .execute(() -> Platform.runLater(() -> { if (ChatWindow.OPEN.get(w.hub) == w) w.pane.newer(); }));
    }

    /** Esc and the bin. */
    void cancel() { cancel("Voice message deleted"); }

    void cancel(String words) {
        if (sending) { w.status.setText("The voice message is being sent"); return; }
        end();
        w.status.setText(words);
    }

    /** The window closes: the microphone and the file go (a send under way finishes on its own). */
    void release() {
        if (!sending) end();
        else stopTick();
    }

    /** Back to the box: the microphone closed, the file deleted, the pill as it was. */
    void end() {
        stopTick();
        if (rec != null) rec.cancel();
        rec = null;
        if (held != null) delete(held.file());
        held = null;
        shown(false);
    }

    /** Recorded and waiting for Enter or Esc (the limit). */
    void hold(String words) {
        stopTick();
        try {
            held = rec.stop();
            rec = null;
            bar.held(held.millis(), words);
        } catch (IOException e) {
            end();
            w.status.setText("No voice message: " + e.getMessage());
        }
    }

    void stopTick() {
        if (tick != null) tick.stop();
        tick = null;
    }

    void shown(boolean on) {
        w.pane.voice(on);
        if (!on) w.pane.compose.focus();
    }

    static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            Log.warn("voice message file not deleted: " + e.getMessage());
        }
    }
}
