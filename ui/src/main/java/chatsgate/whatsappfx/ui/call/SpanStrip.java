package chatsgate.whatsappfx.ui.call;

import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import module java.base;

/**
 * The call from start to end as a strip: red where it was transcribed (on, off, on again), and under it a grey bar for the audio,
 * recorded the whole call. Times of day at the start, at each switch and at the end.
 */
final class SpanStrip {

    static final double TALL = 8;

    final VBox node = new VBox(3);
    final Pane bars = new Pane(), axis = new Pane();
    final Label caption = new Label();

    SpanStrip() {
        bars.setPrefHeight(TALL * 2 + 3);
        bars.setMinHeight(TALL * 2 + 3);
        axis.setPrefHeight(16);
        axis.setMinHeight(16);
        caption.getStyleClass().add("stats");
        caption.setWrapText(true);
        node.getChildren().addAll(bars, axis, caption);
    }

    /** {@code spans}: [from, to] while transcribing, in seconds on the call clock like {@code from} and {@code to}. */
    void show(double from, double to, List<double[]> spans, boolean audio, DoubleFunction<String> hms, double width) {
        bars.getChildren().clear();
        axis.getChildren().clear();
        var span = Math.max(1, to - from);
        var back = new Rectangle(width, TALL);
        back.getStyleClass().add("strip-back");
        bars.getChildren().add(back);
        var marks = new TreeSet<Double>(List.of(from, to));
        for (var s : spans) {
            var a = Math.max(from, s[0]);
            var b = Math.min(to, s[1]);
            if (b <= a) continue;
            var r = new Rectangle((a - from) * width / span, 0, Math.max(2, (b - a) * width / span), TALL);
            r.getStyleClass().add("strip-on");
            bars.getChildren().add(r);
            marks.add(a);
            marks.add(b);
        }
        if (audio) {
            var r = new Rectangle(0, TALL + 3, width, TALL);
            r.getStyleClass().add("strip-audio");
            bars.getChildren().add(r);
        }
        var last = -100.0;
        for (var t : marks) {
            var x = (t - from) * width / span;
            if (x - last < 56 && t != to) continue;
            var l = new Label(hms.apply(t));
            l.getStyleClass().add("strip-time");
            l.setLayoutX(Math.clamp(x - 24, 0, width - 48));
            axis.getChildren().add(l);
            last = x;
        }
        caption.setText("Red: transcribed." + (audio ? " Grey: the audio, recorded the whole call." : ""));
    }
}
