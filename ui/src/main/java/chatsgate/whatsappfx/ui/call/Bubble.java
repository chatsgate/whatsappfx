package chatsgate.whatsappfx.ui.call;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.util.Duration;

import module java.base;

/**
 * One line as a chat bubble: the other person on the left, Me on the right, the name, the time of day and one small mark (still
 * being refined, changed by the better text, agreed, written on this PC, corrected by you, an echo), and the words.
 */
final class Bubble {

    static final double AVATAR = 26;

    final HBox row = new HBox(6);
    final VBox box = new VBox(1);
    final Label name = new Label(), time = new Label(), mark = new Label(), tag = new Label(), heard = new Label();
    final HBox head = new HBox(8, name, tag, grow(), time, mark);
    final BubbleText text = new BubbleText();
    final Region space = new Region();
    Node avatar;
    FadeTransition shimmer;
    CallLine line;

    Bubble(CallLine l, StreamContext ctx) {
        line = l;
        box.getStyleClass().addAll("bubble", l.me() ? "bubble-out" : "bubble-in");
        name.getStyleClass().add("bubble-name");
        time.getStyleClass().add("bubble-time");
        head.setAlignment(Pos.BASELINE_LEFT);
        heard.getStyleClass().add("bubble-heard");
        heard.setWrapText(true);
        box.getChildren().addAll(head, text.flow, heard);
        box.setMaxWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(box, Priority.NEVER);
        space.setMinWidth(AVATAR);
        avatar = ctx.avatar(l.me(), AVATAR);
        row.setAlignment(l.me() ? Pos.TOP_RIGHT : Pos.TOP_LEFT);
        row.getStyleClass().add("bubble-row");
        row.getProperties().put(Bubble.class, this);
    }

    void show(CallLine l, StreamContext ctx, List<Cut> cuts, boolean withAvatar) {
        line = l;
        name.setText(l.speaker());
        time.setText(ctx.hms(l.start()));
        look(l, ctx);
        text.fill(l, cuts, ctx.now, ctx.nowMs, ctx.find, ctx.matchIn(l));
        var showHeard = l.corrected() && l.id().equals(ctx.selected);
        heard.setText(showHeard ? "heard: " + l.machine() : "");
        heard.setVisible(showHeard);
        heard.setManaged(showHeard);
        box.maxWidthProperty().bind(row.widthProperty().multiply(ctx.wide ? 0.62 : 0.8));
        var side = ctx.narrow ? null : withAvatar && !l.echo() ? avatar : space;
        var kids = side == null ? List.<Node>of(box) : l.me() ? List.of(box, side) : List.of(side, box);
        if (!row.getChildren().equals(kids)) row.getChildren().setAll(kids);
    }

    void look(CallLine l, StreamContext ctx) {
        var c = box.getStyleClass();
        toggle(c, "bubble-sel", l.id().equals(ctx.selected));
        toggle(c, "bubble-you", l.corrected());
        toggle(c, "bubble-echo", l.echo());
        var refining = l.refining(ctx.enhancing, ctx.nowMs) && !l.corrected();
        toggle(c, "bubble-refining", refining);
        shimmer(refining);
        tag.setText(l.echo() ? "echo of " + ctx.contact : "");
        tag.getStyleClass().setAll("mk", "mk-tag");
        tag.setVisible(l.echo());
        tag.setManaged(l.echo());
        String[] m = l.corrected() ? new String[]{"✎ corrected by you", "mk-you"}
                : l.local() ? new String[]{"local", "mk-loc"}
                : refining ? new String[]{"○ refining", "mk-wait"}
                : l.enhanced() && !l.agreed() ? new String[]{"✦", "mk-enh"}
                : l.agreed() ? new String[]{"✓", "mk-same"}
                : new String[]{"", "mk"};
        mark.setText(m[0]);
        mark.getStyleClass().setAll("mk", m[1]);
    }

    void shimmer(boolean on) {
        if (on && shimmer == null) {
            shimmer = new FadeTransition(Duration.millis(650), text.flow);
            shimmer.setFromValue(1);
            shimmer.setToValue(0.6);
            shimmer.setAutoReverse(true);
            shimmer.setCycleCount(Animation.INDEFINITE);
            shimmer.play();
        } else if (!on && shimmer != null) {
            shimmer.stop();
            shimmer = null;
            text.flow.setOpacity(1);
        }
    }

    void stop() {
        shimmer(false);
        text.stop();
    }

    static void toggle(List<String> classes, String c, boolean on) {
        if (on && !classes.contains(c)) classes.add(c);
        else if (!on) classes.remove(c);
    }

    static Region grow() {
        var r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }
}
