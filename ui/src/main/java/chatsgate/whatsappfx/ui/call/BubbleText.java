package chatsgate.whatsappfx.ui.call;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;

import module java.base;

/**
 * The words of one bubble as a TextFlow: runs of the same look, a tick (and "Me from here") where the other person cut in, the
 * words the better text changed underlined for a few seconds, find matches lit, and a blinking bar after a line still spoken.
 * Each child remembers where its characters start, so a click can be turned into the word under it.
 */
final class BubbleText {

    static final int CHANGED = 1, MARK = 2, CUR = 4;
    static final String FROM = "bubble-text-from";

    final TextFlow flow = new TextFlow();
    String shown = "";
    FadeTransition blink;

    BubbleText() { flow.getStyleClass().add("bubble-text"); }

    void fill(CallLine l, List<Cut> cuts, double now, long nowMs, String find, int cur) {
        if (blink != null) blink.stop();
        var words = Words.of(l.shown());
        shown = String.join(" ", words);
        var starts = new int[words.size()];
        for (int i = 0, at = 0; i < words.size(); at += words.get(i).length() + 1, i++) starts[i] = at;
        var look = new int[shown.length()];
        if (!l.corrected() && nowMs < l.changedUntil)
            for (var i : l.changed) if (i < words.size()) for (var c = starts[i]; c < starts[i] + words.get(i).length(); c++) look[c] |= CHANGED;
        marks(look, find, cur);
        var cutAt = new TreeMap<Integer, List<Cut>>();
        var span = Math.max(0.1, l.endBy(now) - l.start());
        for (var c : cuts) {
            var k = (int) Math.round(words.size() * (c.at() - l.start()) / span);
            if (words.size() > 1) cutAt.computeIfAbsent(Math.clamp(k, 1, words.size() - 1), x -> new ArrayList<>()).add(c);
        }
        var kids = new ArrayList<Node>();
        var from = 0;
        for (var c = 0; c <= shown.length(); c++) {
            var word = Arrays.binarySearch(starts, c);
            var boundary = c == shown.length() || c > from && look[c] != look[from] || word > 0 && cutAt.containsKey(word);
            if (!boundary) continue;
            if (c > from) kids.add(run(shown.substring(from, c), look[from], l.partial(), from));
            if (word > 0 && cutAt.containsKey(word)) for (var cut : cutAt.get(word)) kids.addAll(tick(cut));
            from = c;
        }
        if (l.partial()) kids.add(caret());
        flow.getChildren().setAll(kids);
    }

    /** Lights every place {@code find} occurs; the {@code cur}-th of them (counted over the whole transcript by the caller) is the current one. */
    void marks(int[] look, String find, int cur) {
        if (find == null || find.isBlank()) return;
        var low = shown.toLowerCase(Locale.ROOT);
        var q = find.toLowerCase(Locale.ROOT);
        for (int at = low.indexOf(q), n = 0; at >= 0; at = low.indexOf(q, at + q.length()), n++)
            for (var c = at; c < at + q.length(); c++) look[c] |= n == cur ? MARK | CUR : MARK;
    }

    static int count(String text, String find) {
        if (find == null || find.isBlank()) return 0;
        var n = 0;
        var low = String.join(" ", Words.of(text)).toLowerCase(Locale.ROOT);
        for (int at = low.indexOf(find.toLowerCase(Locale.ROOT)); at >= 0; at = low.indexOf(find.toLowerCase(Locale.ROOT), at + find.length())) n++;
        return n;
    }

    Node run(String s, int look, boolean partial, int from) {
        if ((look & CUR) != 0) {
            var cur = new Label(s);
            cur.getStyleClass().add("tx-cur");
            cur.getProperties().put(FROM, from);
            return cur;
        }
        var t = new Text(s);
        t.getStyleClass().add("tx");
        if (partial) t.getStyleClass().add("tx-partial");
        if ((look & CHANGED) != 0) t.getStyleClass().add("tx-changed");
        if ((look & MARK) != 0) t.getStyleClass().add("tx-mark");
        t.getProperties().put(FROM, from);
        return t;
    }

    static List<Node> tick(Cut c) {
        var bar = new Region();
        bar.getStyleClass().add("cut");
        bar.setMinSize(2, 15);
        bar.setPrefSize(2, 15);
        bar.setMaxSize(2, 15);
        if (c.label() == null) return List.of(bar, new Text(" "));
        var label = new Label(c.label());
        label.getStyleClass().add("cut-label");
        return List.of(bar, label, new Text(" "));
    }

    Node caret() {
        var bar = new Region();
        bar.getStyleClass().add("caret");
        bar.setMinSize(2, 14);
        bar.setPrefSize(2, 14);
        blink = new FadeTransition(Duration.millis(500), bar);
        blink.setFromValue(1);
        blink.setToValue(0.1);
        blink.setAutoReverse(true);
        blink.setCycleCount(Animation.INDEFINITE);
        blink.play();
        return bar;
    }

    /** The index in {@link #shown} of the word under a point of the flow, or -1. */
    int wordAt(Point2D p) {
        var hit = flow.hitTest(p).getCharIndex();
        var at = 0;
        for (var n : flow.getChildren()) {
            var len = n instanceof Text t ? t.getText().length() : 1;
            if (hit < at + len) {
                if (!(n.getProperties().get(FROM) instanceof Integer from)) return -1;
                var c = Math.min(from + Math.max(0, hit - at), shown.length());
                return (int) shown.substring(0, c).chars().filter(ch -> ch == ' ').count();
            }
            at += len;
        }
        return -1;
    }

    void stop() { if (blink != null) blink.stop(); }
}
