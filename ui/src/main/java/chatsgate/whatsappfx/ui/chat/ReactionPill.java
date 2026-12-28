package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.theme.Scale;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.text.TextFlow;

import module java.base;

/** The reactions on a message as WhatsApp draws them: a small pill hanging off the bubble, up to three different emoji and a count. */
final class ReactionPill extends TextFlow {

    ReactionPill() {
        getStyleClass().add("reaction-pill");
        setMaxWidth(Region.USE_PREF_SIZE);
    }

    /** False when there is nothing to show. */
    boolean set(List<String> reactions, String mine) {
        if (reactions == null || reactions.isEmpty()) return false;
        var kinds = new LinkedHashSet<String>();
        kinds.addAll(reactions);
        var shown = String.join("", kinds.stream().limit(3).toList());
        getChildren().setAll(Emoji.texts(shown, Scale.LABEL));
        if (reactions.size() > 1) getChildren().addAll(Emoji.texts(" " + reactions.size(), Scale.SMALL + " -fx-fill: -wa-bub-time;"));
        Tips.on(this, reactions.size() + (reactions.size() == 1 ? " reaction" : " reactions") + (mine != null ? ", yours: " + mine : ""));
        return true;
    }
}
