package chatsgate.whatsappfx.ui.compose;

import javafx.beans.value.ObservableBooleanValue;
import javafx.scene.Node;
import javafx.scene.control.TextArea;

import module java.base;

/** The plain text box: what is typed is sent as it is, so WhatsApp's *bold* and _italic_ are typed by hand. */
public final class PlainCompose implements Compose {

    final TextArea area = new TextArea();

    PlainCompose() {
        area.setPromptText("Type a message");
        area.setWrapText(true);
        area.setPrefRowCount(1);
        area.getStyleClass().add("compose-box");
    }

    @Override public Node node() { return area; }

    @Override public Node tools() { return null; }

    @Override public boolean focused() { return area.isFocused(); }

    @Override public void focus() { area.requestFocus(); }

    @Override public String draft() { return area.getText(); }

    @Override public void restore(String draft) {
        area.setText(draft);
        area.positionCaret(draft.length());
    }

    @Override public String outgoing() { return area.getText().strip(); }

    @Override public void set(String whatsappText) { restore(whatsappText); }

    @Override public void clear() { area.clear(); }

    @Override public void insert(String text) { area.insertText(area.getCaretPosition(), text); }

    @Override public ObservableBooleanValue empty() { return area.textProperty().isEmpty(); }

    @Override public boolean newline() {
        area.insertText(area.getCaretPosition(), "\n");
        return true;
    }

    @Override public boolean dictates() { return false; }

    @Override public void dictate() {}

    @Override public boolean busy() { return false; }

    @Override public boolean stop() { return false; }

    @Override public void nextIssue() {}

    @Override public void restyle(Map<String, String> roles, boolean dark) {}

    @Override public void close() {}
}
