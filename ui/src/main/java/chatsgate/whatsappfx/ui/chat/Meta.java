package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/**
 * What sits in the bottom right corner of a bubble: "Edited", a star, the time. Over a picture without a caption it is white on a
 * dark scrim. No delivery ticks: the connector does not receive WhatsApp's receipts yet, and ticks are not drawn without them.
 */
final class Meta extends HBox {

    final Label edited = new Label("Edited"), star = new Label("★"), time = new Label();

    Meta() {
        super(4);
        getChildren().addAll(edited, star, time);
        setAlignment(Pos.BOTTOM_RIGHT);
        setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        for (var l : new Label[]{edited, star, time}) l.getStyleClass().add("msg-time");
    }

    void set(Msg m, boolean overPicture) {
        edited.setVisible(m.edited());
        edited.setManaged(m.edited());
        star.setVisible(m.starred());
        star.setManaged(m.starred());
        time.setText(m.id() == null ? "sending…" : Times.clock(Albums.members(m).getLast().ts()));
        getStyleClass().setAll("msg-meta");
        if (overPicture) getStyleClass().add("msg-meta-over");
    }
}
