package chatsgate.whatsappfx.ui.call;

import javafx.geometry.Pos;
import javafx.scene.layout.FlowPane;

/**
 * The round buttons: mute, video (later), the transcript switch (white while transcribing, the same as F6) and hang up. In a row
 * under the transcript, without words in a narrow window, two by two in the wide window's left column.
 */
final class CallButtons {

    final CallButton mute = new CallButton("mic", "Mute", false), video = new CallButton("video", "Video", false),
            transcript = new CallButton("cc", "Transcribe", false), end = new CallButton("call-end", "End", true);
    final FlowPane node = new FlowPane(mute.node, video.node, transcript.node, end.node);

    CallButtons(Runnable onMute, Runnable onTranscript, Runnable onEnd) {
        mute.onPress(onMute).tip("Mute (F2)");
        video.tip("Video calls come later").node.setDisable(true);
        transcript.onPress(onTranscript).tip("Transcript on or off (F6)");
        end.onPress(onEnd).tip("Hang up (F4)");
        node.setAlignment(Pos.CENTER);
        node.getStyleClass().add("call-buttons");
    }

    /** {@code size} of the discs; {@code words} under them; {@code grid}: two by two. */
    void arrange(double size, boolean words, boolean grid) {
        for (var b : new CallButton[]{mute, video, transcript, end}) b.resize(size, words);
        node.setHgap(grid ? 20 : size >= 56 ? 22 : size >= 46 ? 18 : 14);
        node.setVgap(14);
        node.setPrefWrapLength(grid ? 2 * size + 40 : 4 * (size + 40));
        node.setMaxWidth(grid ? 2 * size + 40 : Double.MAX_VALUE);
    }

    void show(boolean muted, boolean transcribing, boolean canTranscribe) {
        if (mute.on != muted) mute.look(muted ? "mic-off" : "mic", muted ? "Unmute" : "Mute", muted);
        if (transcript.on != transcribing || !transcript.caption.getText().equals(transcribing ? "Transcript" : "Transcribe"))
            transcript.look("cc", transcribing ? "Transcript" : "Transcribe", transcribing);
        transcript.node.setDisable(!canTranscribe);
    }

    void ended() {
        mute.node.setDisable(true);
        end.node.setDisable(true);
        transcript.node.setDisable(true);
    }
}
