package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import module java.base;

/**
 * The call has ended and the window stays open with the transcript: where it is saved, a short count, the stretches that were
 * transcribed, the audio file, and big buttons for what makes sense now (open, copy, edit, delete the audio, chat, close).
 */
final class EndedPanel {

    final VBox summary = new VBox(3);
    final Label when = new Label(), path = new Label(), stats = new Label(), finishing = new Label(), sound = new Label();
    final SpanStrip strip = new SpanStrip();
    final FlowPane actions = new FlowPane(8, 8);
    final Map<String, HBox> buttons = new LinkedHashMap<>();

    EndedPanel() {
        summary.getStyleClass().add("summary");
        summary.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        path.getStyleClass().add("path");
        stats.getStyleClass().add("stats");
        finishing.getStyleClass().addAll("stats", "stats-busy");
        sound.getStyleClass().add("stats");
        for (var l : new Label[]{when, path, stats, finishing, sound}) l.setWrapText(true);
        summary.getChildren().addAll(when, path, stats, finishing, strip.node, sound);
        actions.getStyleClass().add("actions");
        actions.setAlignment(Pos.CENTER);
    }

    HBox button(String key, String icon, String word, boolean primary, Runnable r) {
        var k = Keys.cap(key);
        var w = new Label(word);
        var b = new HBox(8, CallIcons.of(icon, 18, javafx.scene.paint.Color.GRAY, primary ? "ink-on-accent" : "ink-2"), w, k);
        b.getStyleClass().addAll("abtn", primary ? "abtn-p" : "abtn-plain");
        b.setAlignment(Pos.CENTER);
        b.setOnMouseClicked(e -> r.run());
        Tips.on(b, word, key);
        return b;
    }

    void actions(List<HBox> shown) {
        if (!actions.getChildren().equals(shown)) actions.getChildren().setAll(shown);
    }

    void word(String key, String word, String style) {
        var b = buttons.get(key);
        if (b == null) return;
        ((Label) b.getChildren().get(1)).setText(word);
        Bubble.toggle(b.getStyleClass(), "abtn-danger", style != null);
    }

    void show(String span, String file, String count, String busy, String audio) {
        when.setText(span);
        path.setText(file == null ? "" : file);
        path.setVisible(file != null);
        path.setManaged(file != null);
        stats.setText(count);
        finishing.setText(busy == null ? "" : busy);
        finishing.setVisible(busy != null);
        finishing.setManaged(busy != null);
        sound.setText(audio == null ? "" : audio);
        sound.setVisible(audio != null);
        sound.setManaged(audio != null);
    }

    void strip(boolean show) {
        strip.node.setVisible(show);
        strip.node.setManaged(show);
    }
}
