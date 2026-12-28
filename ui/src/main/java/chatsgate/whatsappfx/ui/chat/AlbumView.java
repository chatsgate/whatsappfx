package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.theme.Scale;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

import module java.base;

/**
 * An album in a bubble: up to four square tiles two across, the last saying how many more there are. A click on a tile opens it (a
 * photo in the viewer, a video in its app); a right click is that one message's menu.
 */
final class AlbumView {

    static final double TILE = 148, GAP = 3;
    static final int SHOWN = 4;

    final MessagePane pane;
    final GridPane grid = new GridPane(GAP, GAP);
    final StackPane node = new StackPane(grid);
    /** Read by the decoding threads too. */
    volatile Msg shown;

    AlbumView(MessagePane pane) {
        this.pane = pane;
        node.setMaxSize(TILE * 2 + GAP, javafx.scene.layout.Region.USE_PREF_SIZE);
    }

    /** Lets go of the pictures. */
    void clear() {
        shown = null;
        if (!grid.getChildren().isEmpty()) grid.getChildren().clear();
    }

    void set(Msg m) {
        shown = m;
        grid.getChildren().clear();
        var all = m.album();
        var n = Math.min(SHOWN, all.size());
        for (var i = 0; i < n; i++) {
            var wide = n == 3 && i == 2;
            var more = i == SHOWN - 1 ? all.size() - SHOWN : 0;
            grid.add(tile(all.get(i), wide ? TILE * 2 + GAP : TILE, more), i % 2, i / 2, wide ? 2 : 1, 1);
        }
    }

    private StackPane tile(Msg m, double width, int more) {
        var p = m.pic();
        var view = new ImageView();
        view.setSmooth(true);
        view.setFitWidth(width);
        view.setFitHeight(TILE);
        var tile = new StackPane(view);
        tile.setMinSize(width, TILE);
        tile.setMaxSize(width, TILE);
        tile.setClip(new Rectangle(width, TILE));
        tile.setStyle("-fx-background-color: rgba(128,128,128,0.25);");
        tile.setCursor(Cursor.HAND);
        if (p.thumb64() != null) crop(view, new Image(new ByteArrayInputStream(Base64.getDecoder().decode(p.thumb64()))), width);
        if (AttachView.drawable(p)) {
            var of = shown;
            var scale = Math.max(1, Math.min(3, javafx.stage.Screen.getPrimary().getOutputScaleX()));
            // the tile is cut out of the picture, which is decoded just large enough to cover it; of an unknown shape twice as large
            var cover = Math.max(width / Math.max(1, p.w()), TILE / Math.max(1, p.h()));
            var known = p.w() > 0 && p.h() > 0 && Math.max(p.w() * cover, p.h() * cover) <= width * 2;
            var pw = (int) Math.ceil((known ? p.w() * cover : width * 2) * scale);
            var ph = (int) Math.ceil((known ? p.h() * cover : width * 2) * scale);
            var side = Math.max(pw, ph); // as a square: a file lying on its side against the stored size covers the tile too
            Thumbs.load(p.file(), side, side, () -> shown == of && !pane.closed, img -> { if (shown == of) crop(view, img, width); });
        }
        if (more > 0) {
            var label = new Label("+" + more);
            label.setStyle("-fx-text-fill: white; -fx-background-color: rgba(0,0,0,0.45);" + Scale.DISPLAY);
            label.setMinSize(width, TILE);
            label.setAlignment(Pos.CENTER);
            tile.getChildren().add(label);
        } else if ("video".equals(p.kind())) {
            var play = new Label("▶");
            play.getStyleClass().add("msg-play");
            tile.getChildren().add(play);
        }
        tile.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY || e.getClickCount() != 1) return;
            if (more > 0) { var w = ChatWindow.current(pane.data.hub); if (w != null) PhotoViewer.show(w, m); }
            else Attachments.open(pane, m);
        });
        tile.setOnContextMenuRequested(e -> {
            var w = ChatWindow.current(pane.data.hub);
            if (w == null || !m.actionable()) return;
            MessageMenu.of(w, m).show(tile, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        return tile;
    }

    /** The middle of the picture, in the tile's shape. */
    static void crop(ImageView view, Image img, double width) {
        var ratio = width / TILE;
        var w = Math.min(img.getWidth(), img.getHeight() * ratio);
        var h = w / ratio;
        view.setImage(img);
        view.setViewport(new Rectangle2D((img.getWidth() - w) / 2, (img.getHeight() - h) / 2, w, h));
    }
}
