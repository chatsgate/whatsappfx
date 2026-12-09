package chatsgate.whatsappfx.ui.chat;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** A chat list row: avatar, name and time, then the last line and an unread badge. */
final class ChatCell extends ListCell<ChatRow> {

    final ChatData data;
    final Avatar avatar;
    final OneLine name = new OneLine(22);
    final Label time = new Label();
    final OneLine snippet = new OneLine(20);
    final Label badge = new Label();
    final javafx.scene.text.TextFlow pin = new javafx.scene.text.TextFlow();
    final Label tags = new Label();
    final HBox root;

    ChatCell(ChatData data) {
        this.data = data;
        this.avatar = new Avatar(46, data.pictures);
        time.getStyleClass().add("chat-time");
        badge.getStyleClass().add("unread-badge");
        badge.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        time.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox.setHgrow(name, Priority.ALWAYS);
        HBox.setHgrow(snippet, Priority.ALWAYS);
        var top = new HBox(8, name, time);
        top.setAlignment(Pos.CENTER_LEFT);
        pin.getChildren().setAll(Emoji.texts("📌", "-fx-font-size: 12px;"));
        pin.setMinWidth(Region.USE_PREF_SIZE);
        tags.getStyleClass().add("list-tag");
        tags.setMaxWidth(110);
        var bottom = new HBox(8, snippet, tags, pin, badge);
        bottom.setAlignment(Pos.CENTER_LEFT);
        var text = new VBox(2, top, bottom);
        text.setAlignment(Pos.CENTER_LEFT);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        root = new HBox(12, avatar, text);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(9, 10, 9, 10));
        root.getStyleClass().add("chat-row");
        setPrefWidth(0); // the list sets the width; the row must not widen it
        setText(null);
    }

    @Override
    protected void updateItem(ChatRow row, boolean empty) {
        super.updateItem(row, empty);
        if (empty || row == null) {
            setGraphic(null);
            return;
        }
        avatar.set(row.name, row.jid, row.group);
        name.set(row.name, "-fx-font-size: 15px;");
        time.setText(Times.list(row.lastTs));
        var waiting = row.unread > 0 || row.marked;
        time.getStyleClass().remove("chat-time-unread");
        if (waiting) time.getStyleClass().add("chat-time-unread");
        badge.setText(row.unread > 0 ? String.valueOf(row.unread) : " "); // marked as unread: a dot, as the phone draws it
        badge.setVisible(waiting);
        badge.setManaged(waiting);
        tags.setText(String.join(", ", row.lists));
        tags.setVisible(!row.lists.isEmpty());
        tags.setManaged(!row.lists.isEmpty());
        pin.setVisible(row.pinned > 0);
        pin.setManaged(row.pinned > 0);
        snippet.set(row.line(), "-fx-fill: -wa-frame-muted; -fx-font-size: 13.5px;");
        if (!row.asked) fetchSnippet(row);
        setGraphic(root);
    }

    /** Once per row, on the io thread, and drawn only if this cell still shows that row. */
    void fetchSnippet(ChatRow row) {
        row.asked = true;
        data.snippets.execute(() -> {
            row.snippet = data.snippet(row.jid);
            Platform.runLater(() -> {
                if (getItem() == row) snippet.set(row.line(), "-fx-fill: -wa-frame-muted; -fx-font-size: 13.5px;");
                // the cell that asked was meant for another row by now (the list makes and drops cells as it first sizes itself): the
                // one that shows this row asked no more, and stayed blank until the next refresh
                else if (getListView() != null) getListView().refresh();
            });
        });
    }
}
