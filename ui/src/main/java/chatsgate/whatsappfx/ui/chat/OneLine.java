package chatsgate.whatsappfx.ui.chat;

import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextFlow;

import module java.base;

/**
 * Text on exactly one line, cut with "…" where it does not fit, never a second line peeking out (PRP 0018): a chat's name and last
 * message in the list, the open chat's title. Drawn as {@link RichText} draws (emoji in their font, links and mentions coloured, none
 * clickable). The cut falls between whole characters (an emoji with its joiners, a letter with its vowel sign), found by halving,
 * and is made again only when the width or the text changes.
 */
final class OneLine extends javafx.scene.layout.Region {

    final TextFlow flow = new TextFlow();
    final double lineHeight;
    String text = "", style = "";
    double fittedFor = -1;

    OneLine(double lineHeight) {
        this.lineHeight = lineHeight;
        getChildren().add(flow);
        setMinWidth(0);
        setMinHeight(lineHeight);
        setPrefHeight(lineHeight);
        setMaxHeight(lineHeight);
        var clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
    }

    OneLine set(String s, String style) {
        text = s == null ? "" : s;
        this.style = style;
        fittedFor = -1;
        show(text);
        requestLayout();
        return this;
    }

    /** What the text is, cut or not. */
    String shown() {
        var sb = new StringBuilder();
        for (var n : flow.getChildren()) if (n instanceof javafx.scene.text.Text t) sb.append(t.getText());
        return sb.toString();
    }

    @Override protected double computePrefWidth(double height) { return 0; }

    @Override protected double computePrefHeight(double width) { return lineHeight; }

    @Override protected void layoutChildren() {
        var w = Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset());
        if (Math.abs(w - fittedFor) >= 0.5) fit(w);
        flow.resizeRelocate(snappedLeftInset(), snappedTopInset(), Math.max(w, width()) + 1, lineHeight);
    }

    void fit(double w) {
        fittedFor = w;
        if (show(text) <= w) return;
        var cuts = new ArrayList<Integer>();
        var it = BreakIterator.getCharacterInstance();
        it.setText(text);
        for (var b = it.first(); b != BreakIterator.DONE; b = it.next()) cuts.add(b);
        int lo = 0, hi = cuts.size() - 1;
        while (lo < hi) {
            var mid = (lo + hi + 1) / 2;
            if (show(cut(cuts.get(mid))) <= w) lo = mid;
            else hi = mid - 1;
        }
        show(cut(cuts.get(lo)));
    }

    String cut(int at) { return text.substring(0, at).stripTrailing() + "…"; }

    /** Draws {@code s} and says how wide it is on one line. */
    double show(String s) {
        flow.getChildren().setAll(RichText.nodes(s, style, false));
        return width();
    }

    double width() {
        flow.applyCss();
        return flow.prefWidth(-1);
    }
}
