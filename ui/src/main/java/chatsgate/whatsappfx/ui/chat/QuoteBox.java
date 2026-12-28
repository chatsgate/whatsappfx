package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.theme.Scale;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** The quoted message at the top of a reply: a bar and the name in the quoted sender's colour, then up to two lines of what they said. */
final class QuoteBox extends HBox {

    final Region bar = new Region();
    final Label who = new Label(), words = new Label();

    QuoteBox() {
        var lines = new VBox(1, who, words);
        lines.setMinWidth(0);
        lines.setPadding(new javafx.geometry.Insets(5, 10, 6, 8));
        HBox.setHgrow(lines, Priority.ALWAYS);
        getChildren().addAll(bar, lines);
        bar.setMinWidth(4);
        bar.setMaxWidth(4);
        getStyleClass().add("msg-quote");
        who.getStyleClass().add("quote-who");
        words.getStyleClass().add("quote-text");
        words.setWrapText(true);
        words.setMaxHeight(38);
        setMaxWidth(Double.MAX_VALUE);
    }

    void set(Msg m) {
        var you = "You".equals(m.quoteWho());
        var colour = you ? "-wa-accent-ink" : Avatar.COLORS[Math.floorMod(String.valueOf(m.quoteWho()).hashCode(), Avatar.COLORS.length)];
        bar.setStyle("-fx-background-color: " + colour + "; -fx-background-radius: " + Scale.of("r-s") + " 0 0 " + Scale.of("r-s") + ";");
        who.setText(m.quoteWho() == null || m.quoteWho().isBlank() ? "Message" : m.quoteWho());
        who.setStyle("-fx-text-fill: " + colour + ";");
        var text = m.quoteText() == null || m.quoteText().isBlank() ? null : chatsgate.whatsappfx.ui.format.WhatsappFormat.oneLine(m.quoteText());
        var kind = m.quoteKind() == null ? null : switch (m.quoteKind()) {
            case "image" -> "Photo"; case "video" -> "Video"; case "audio" -> "Audio"; case "document" -> "Document";
            case "sticker" -> "Sticker"; case "contact" -> "Contact"; case "location" -> "Location"; case "poll" -> "Poll"; default -> null;
        };
        words.setText(kind != null && text != null ? kind + " · " + text : kind != null ? kind : text != null ? text : "Message");
    }
}
