package chatsgate.whatsappfx.ui.call;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import module java.base;

/** The amber line under the header when transcription is not the usual Deepgram and Groq: who writes now and what that means. */
final class Banner {

    final TextFlow node = new TextFlow();
    String shown = "";

    Banner() {
        node.getStyleClass().add("banner");
        node.setVisible(false);
        node.setManaged(false);
    }

    void show(boolean on, LiveEngine engine, String trouble, boolean enhancing, boolean audio) {
        var parts = !on ? List.<Node>of() : switch (engine) {
            case LOCAL -> List.of(bold("Deepgram is not answering."), text(" Transcribing on this " + chatsgate.whatsappfx.wire.Os.DEVICE + " instead "), tag("experimental"),
                    text(": slower and heavier on the processor. It was not loaded until now, so the first words may take a few seconds."));
            case GROQ_ALONE -> List.of(bold("Deepgram is not answering."), text(" Groq writes each sentence once it is finished, so there are no live words for now."));
            case STOPPED -> List.of(bold("Transcription stopped."), text(" No speech service answers" + (trouble == null ? "" : " (" + trouble + ")") + "."
                    + (audio ? " The call's audio is still recorded." : "")));
            case CLOUD -> trouble != null && trouble.startsWith("second pass")
                    ? List.of(bold("Groq is not answering."), text(" Deepgram's text stays as it is until Groq is back."))
                    : List.<Node>of();
        };
        var key = parts.stream().map(n -> n instanceof Text t ? t.getText() : n instanceof Label l ? l.getText() : "").reduce("", String::concat);
        if (!key.equals(shown)) {
            shown = key;
            node.getChildren().setAll(parts);
        }
        node.setVisible(!parts.isEmpty());
        node.setManaged(!parts.isEmpty());
    }

    static Text bold(String s) {
        var t = text(s);
        t.getStyleClass().add("banner-bold");
        return t;
    }

    static Text text(String s) {
        var t = new Text(s);
        t.getStyleClass().add("banner-text");
        return t;
    }

    static Label tag(String s) {
        var l = new Label(s);
        l.getStyleClass().addAll("mk", "mk-loc");
        return l;
    }
}
