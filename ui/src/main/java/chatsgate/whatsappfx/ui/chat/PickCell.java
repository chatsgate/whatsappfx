package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.theme.Scale;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A chat in "Forward to": its tick, its picture, its name and number (or "Group"); a click ticks it. */
final class PickCell extends ListCell<ChatRow> {

    final ForwardPicker picker;
    final CheckBox tick = new CheckBox();
    final Avatar avatar;
    final OneLine name = new OneLine(21);
    final Label sub = new Label();
    final HBox root;

    PickCell(ForwardPicker picker) {
        this.picker = picker;
        avatar = new Avatar(40, picker.w.data.pictures);
        tick.getStyleClass().add("msg-tick");
        tick.setMouseTransparent(true);
        tick.setFocusTraversable(false);
        sub.getStyleClass().add("chat-sub");
        var text = new VBox(1, name, sub);
        text.setMinWidth(0);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, Priority.ALWAYS);
        root = new HBox(12, tick, avatar, text);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(6, 10, 6, 8));
        setPrefWidth(0);
        setText(null);
        setOnMouseClicked(e -> { if (getItem() != null) picker.toggle(getItem()); });
        picker.version.addListener(o -> paint());
    }

    @Override
    protected void updateItem(ChatRow row, boolean empty) {
        super.updateItem(row, empty);
        if (empty || row == null) { setGraphic(null); return; }
        avatar.set(row.name, row.jid, row.group);
        name.set(row.name, Scale.TITLE);
        sub.setText(row.group ? "Group" : row.phone == null ? "" : "+" + row.phone);
        paint();
        setGraphic(root);
    }

    void paint() {
        var row = getItem();
        tick.setSelected(row != null && picker.picked.contains(row.jid));
    }
}
