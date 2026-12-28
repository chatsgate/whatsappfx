package chatsgate.whatsappfx.ui.notify;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.Palette;
import chatsgate.whatsappfx.ui.Sound;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * A message card and an incoming-call card, as the stack shows them, drawn in a window of their own (the real stack window takes
 * no focus through Win32 calls, which a picture must not make). The ring is off in the scratch home, so nothing is heard; the
 * call card answers nothing (calls are off), it is only drawn.
 */
public final class CardShots {

    private CardShots() {}

    /** FX thread. One message card with this text (PRP 0018): its picture, and the text as the card's label shows it and how tall that is. */
    public static Object[] message(Hub hub, String body) {
        hub.config.notifications(false);
        Sound.use(hub.config);
        var stack = new VBox(8);
        stack.setPadding(new Insets(10, 12, 16, 12));
        stack.setPrefWidth(Cards.WIDTH + 24);
        stack.getStyleClass().add("stack");
        stack.setStyle(Theme.css(Palette.COLOURS.getFirst()));
        var m = new MessageCard(hub, "Lena", body, "15550100006@s.whatsapp.net");
        stack.getChildren().add(m.node);
        var scene = new Scene(stack);
        scene.setFill(Color.web(Theme.role(Palette.COLOURS.getFirst(), "cardStack")));
        scene.getStylesheets().addAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("notify/cards.css"));
        stack.applyCss();
        stack.layout();
        var img = scene.snapshot(null);
        var text = m.text.lookupAll(".text").stream().filter(n -> n instanceof javafx.scene.text.Text).map(n -> ((javafx.scene.text.Text) n).getText()).findFirst().orElse(m.text.getText());
        var out = new Object[]{img, text, m.text.getHeight(), m.text.getFont().getSize()};
        m.closed();
        return out;
    }

    /** FX thread. The stack of {@code hubs}' cards: a message card for each, and one call card for the first. */
    public static Image stack(Hub first, Hub second) {
        first.config.callNotice("card");
        first.config.notifications(false);
        Sound.use(first.config);
        var stack = new VBox(8);
        stack.setPadding(new Insets(10, 12, 16, 12));
        stack.setPrefWidth(Cards.WIDTH + 24);
        stack.getStyleClass().add("stack");
        stack.setStyle(Theme.css(Palette.COLOURS.getFirst()));
        var m = new MessageCard(first, "Ravi  (2 new)", "Can you call me after lunch? I have the March figures ready and want to go through them with you.", "15550100002@s.whatsapp.net");
        var w = new MessageCard(second, "Asha", "Thanks!", "15550100001@s.whatsapp.net");
        var c = new CallCard(first, null, "test-call", "Meera", false);
        stack.getChildren().addAll(c.node, m.node, w.node);
        var scene = new Scene(stack);
        scene.setFill(Color.web(Theme.role(Palette.COLOURS.getFirst(), "cardStack")));
        scene.getStylesheets().addAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("notify/cards.css"));
        stack.applyCss();
        stack.layout();
        var img = scene.snapshot(null);
        for (var k : new Card[]{m, w, c}) k.closed();
        return img;
    }
}
