package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import littlejlib.vertbar.VertBar;

/**
 * The frame of the chats window (PRP 0010, alternative B, approved 2026-12-07): ONE title bar (littlejlib vertbar) across the rail
 * and the chat list, with the app's icon, its title and the three window buttons at the right end of that column; the rail and
 * the list under it; the open chat as a rounded card; the keys line along the bottom; all of it on a wash of the number's colour.
 * Nothing in the bar and the left column depends on the frame's thickness, so the icon, the title and the buttons stay where
 * they are, measured from the window's top-left corner; the thickness is only the card's inset ({@link #thickness}).
 */
final class ChatFrame {

    /** RAIL: the rail's width. HOLDER: the least width of the chat with its frame, whatever the frame; a 760 px window (the least) leaves the list column its 365 px. */
    static final double RAIL = 65, RADIUS = 10, HOLDER = 395, CARD_MIN = 300;

    final VertBar bar;
    final VBox numbers = new VBox(10);
    final VBox rail, strip, root;
    final StackPane shadow = new StackPane(), holder;
    final Region card;
    final Rectangle clip = new Rectangle();
    final HBox foot;
    int thickness = -1;
    /** Why the number cannot connect, a full-width strip over the keys line; hidden while nothing is wrong. */
    final Label trouble = new Label();

    ChatFrame(Stage stage, Image icon, String title, Region side, Region card, Node keys, Label status, Node settings) {
        this.card = card;
        bar = new VertBar(stage).icon(icon).title(title);
        numbers.setAlignment(Pos.TOP_CENTER);
        var railGrow = new Region();
        VBox.setVgrow(railGrow, Priority.ALWAYS);
        rail = new VBox(10, numbers, railGrow, settings);
        rail.setAlignment(Pos.TOP_CENTER);
        rail.setPadding(new Insets(12, 0, 14, 0));
        rail.setMinWidth(RAIL);
        rail.setPrefWidth(RAIL);
        rail.setMaxWidth(RAIL);
        rail.getStyleClass().add("rail");
        var under = new HBox(rail, side);
        HBox.setHgrow(side, Priority.ALWAYS);
        VBox.setVgrow(under, Priority.ALWAYS);
        strip = new VBox(bar, under);
        strip.getStyleClass().add("strip");
        shadow.getStyleClass().add("card-shadow");
        shadow.setMouseTransparent(true);
        clip.widthProperty().bind(card.widthProperty());
        clip.heightProperty().bind(card.heightProperty());
        card.setClip(clip);
        holder = new StackPane(shadow, card);
        holder.getStyleClass().add("card-holder");
        // the chat asks for a fixed least width, the same at every frame thickness: so a narrow window takes width from the list
        // column the same way whatever the frame, and the bar's buttons at the column's end never move with the thickness
        card.setMinWidth(CARD_MIN);
        holder.setMinWidth(HOLDER);
        holder.setPrefWidth(HOLDER);
        HBox.setHgrow(holder, Priority.ALWAYS);
        var body = new HBox(strip, holder);
        VBox.setVgrow(body, Priority.ALWAYS);
        var footGrow = new Region();
        HBox.setHgrow(footGrow, Priority.ALWAYS);
        foot = new HBox(16, keys, footGrow, status);
        foot.setAlignment(Pos.CENTER_LEFT);
        foot.setMinHeight(34);
        foot.setPrefHeight(34);
        foot.setPadding(new Insets(0, 16, 0, 20));
        foot.getStyleClass().add("foot");
        trouble.setStyle("-fx-font-weight: bold; -fx-text-fill: #5C0F0F; -fx-background-color: #FDE2E2; -fx-padding: 8 20 8 20;");
        trouble.setWrapText(true);
        trouble.setMaxWidth(Double.MAX_VALUE);
        trouble.setMinHeight(Region.USE_PREF_SIZE);
        trouble.visibleProperty().bind(trouble.textProperty().isNotEmpty());
        trouble.managedProperty().bind(trouble.visibleProperty());
        root = new VBox(body, trouble, foot);
        root.getStyleClass().add("wa-root");
    }

    /** The coloured frame around the chat card, in pixels: 0 is a plain square chat against the column. Nothing else moves. */
    void thickness(int t) {
        if (t == thickness) return;
        thickness = Math.max(0, t);
        holder.setPadding(new Insets(thickness));
        var round = thickness > 0;
        shadow.setVisible(round);
        clip.setArcWidth(round ? RADIUS * 2 : 0);
        clip.setArcHeight(round ? RADIUS * 2 : 0);
    }

    void title(String text) {
        bar.title(text);
    }

    void icon(Image image) {
        bar.icon(image);
    }
}
