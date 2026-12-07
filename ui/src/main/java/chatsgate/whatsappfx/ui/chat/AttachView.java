package chatsgate.whatsappfx.ui.chat;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import module java.base;

/**
 * The attachment of a bubble: a picture, video or sticker as its thumbnail at once and the file in its place when it is here (decoded
 * at the size drawn, WebP too, see {@link Thumbs}), or a card for a document or voice note (what it is, how big, what a click does). A
 * photo or sticker whose file could not be had says why on it (PRP 0019). One click opens it, downloading it first when needed.
 */
final class AttachView {

    static final double MAX = 300, STICKER = 180;

    final MessagePane pane;
    final ImageView picView = new ImageView();
    final Label play = new Label("▶"), mark = new Label();
    final StackPane pic = new StackPane(picView, play, mark);
    final Label cardIcon = new Label(), cardName = new Label(), cardSub = new Label();
    final HBox card = new HBox(10, cardIcon, new VBox(1, cardName, cardSub));
    Msg shown;

    AttachView(MessagePane pane) {
        this.pane = pane;
        picView.setPreserveRatio(true);
        picView.setSmooth(true);
        play.getStyleClass().add("msg-play");
        StackPane.setAlignment(play, Pos.CENTER);
        mark.getStyleClass().add("pic-mark");
        StackPane.setAlignment(mark, Pos.TOP_LEFT);
        StackPane.setMargin(mark, new Insets(6, 0, 0, 6));
        pic.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        var round = new Rectangle();
        round.setArcWidth(12);
        round.setArcHeight(12);
        round.widthProperty().bind(pic.widthProperty());
        round.heightProperty().bind(pic.heightProperty());
        pic.setClip(round);
        card.setPadding(new Insets(8, 10, 8, 10));
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMinWidth(230);
        card.getStyleClass().add("msg-file");
        cardIcon.getStyleClass().add("msg-file-icon");
        cardName.getStyleClass().add("msg-file-name");
        cardSub.getStyleClass().add("msg-file-sub");
        pic.setOnMouseClicked(e -> { if (e.getClickCount() == 1 && e.getButton() == MouseButton.PRIMARY) open(); });
        card.setOnMouseClicked(e -> { if (e.getClickCount() == 1 && e.getButton() == MouseButton.PRIMARY) open(); });
    }

    /** True when a picture is drawn (so the time can go over it). */
    boolean set(Msg m) {
        shown = m;
        mark.setVisible(false);
        var p = m.pic();
        var drawn = p != null && (p.thumb64() != null || drawable(p));
        CallBox.show(card, p != null && !drawn);
        CallBox.show(pic, drawn);
        if (p == null) { picView.setImage(null); return false; }
        if (!drawn) { showCard(p); picView.setImage(null); return false; }
        play.setVisible("video".equals(p.kind()));
        var why = drawable(p) ? null : why(p);
        mark.setText(why == null ? "" : why);
        mark.setVisible(why != null);
        var thumb = p.thumb64() == null ? null : new Image(new ByteArrayInputStream(Base64.getDecoder().decode(p.thumb64())));
        picView.setImage(thumb);
        var max = "sticker".equals(p.kind()) ? STICKER : MAX;
        double w = p.w() > 0 ? p.w() : thumb != null ? thumb.getWidth() * 2.4 : max;
        double h = p.h() > 0 ? p.h() : thumb != null ? thumb.getHeight() * 2.4 : max;
        var scale = Math.min(max / w, max / h);
        var fw = Math.max(40, w * scale);
        var fh = Math.max(40, h * scale);
        picView.setFitWidth(fw);
        picView.setFitHeight(fh);
        pic.setCursor(Cursor.HAND);
        if (drawable(p)) {
            var s = Math.max(1, Math.min(3, javafx.stage.Screen.getPrimary().getOutputScaleX()));
            Thumbs.load(p.file(), (int) Math.ceil(fw * s), (int) Math.ceil(fh * s), img -> { if (shown == m) picView.setImage(img); });
        }
        return true;
    }

    private void showCard(Pic p) {
        cardIcon.setText(switch (p.kind()) { case "image", "sticker" -> "🖼"; case "video" -> "🎞"; case "audio" -> "🎧"; default -> "📄"; });
        var named = p.name() != null && !p.name().isBlank();
        cardName.setText(named ? p.name() : switch (p.kind()) { case "image" -> "Photo"; case "video" -> "Video"; case "audio" -> "Audio"; case "sticker" -> "Sticker"; default -> "File"; });
        var why = p.file() == null ? why(p) : null;
        cardSub.setText((p.size() > 0 ? size(p.size()) + "  ·  " : "") + (why != null ? why + "  ·  " : "") + (p.file() != null ? "Click to open" : "Click to download and open"));
    }

    /** Why a photo or sticker is not here, when that is known: gone from WhatsApp, a failed try, over the size limit of Settings. */
    String why(Pic p) {
        if (!p.still() || p.file() != null) return null;
        if ("expired".equals(p.state())) return "No longer on WhatsApp";
        if ("failed".equals(p.state())) return "Could not be downloaded";
        if (PicRun.tooBig(p, pane.data.hub.config.maxAttachmentMb() * 1024L * 1024L)) return "Over the size limit";
        return null;
    }

    /** A photo or sticker whose file is here in a format drawn (JPEG, PNG, GIF, BMP, WebP); a video is never drawn from its file. */
    static boolean drawable(Pic p) {
        return p.file() != null && p.still() && p.file().toLowerCase(Locale.ROOT).matches(".*[.](png|jpe?g|gif|bmp|webp)");
    }

    static String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        return String.format("%.1f MB", b / 1048576.0);
    }

    /** Opens the attachment in the system viewer, fetching it first when it is not on this machine. */
    void open() {
        var m = shown;
        if (m == null || m.pic() == null) return;
        var p = m.pic();
        var w = ChatWindow.current(pane.data.hub);
        Consumer<String> say = t -> Platform.runLater(() -> { if (w != null) w.status.setText(t); });
        say.accept(p.file() != null ? "opening …" : "downloading into " + pane.data.hub.config.mediaRoot() + " …");
        pane.data.io.submit(() -> {
            try {
                var f = pane.data.fileOf(p);
                java.awt.Desktop.getDesktop().open(f.toFile());
                say.accept(p.file() != null ? "" : "saved in " + f.getParent());
            } catch (Exception ex) {
                chatsgate.whatsappfx.core.Log.warn("could not open the attachment: " + ex.getMessage());
                say.accept("could not open it: " + ex.getMessage());
            }
        });
    }
}
