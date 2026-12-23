package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.ui.theme.Theme;
import com.google.gson.JsonObject;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import module java.base;

/**
 * One person's card: picture, number, the names known and the about line, with copy and "message". It only shows what is
 * known: nothing is saved to any address book and nothing is sent. F2 copies the number, F3 everything, F4 opens the chat, Esc closes.
 */
final class ContactCard {

    final ChatWindow window;
    final Stage stage = new Stage();
    final String jid, name, phone;
    final GridPane grid = new GridPane();
    final Label note = new Label("Asking WhatsApp …");
    Map<String, String> facts;

    /** FX thread. {@code jid} is the person (never a group); {@code shownName} may be null. */
    static void show(ChatWindow w, String jid, String shownName) {
        new ContactCard(w, jid, shownName).stage.show();
    }

    /** The jid without its device part: "123:4@lid" is the person "123@lid". */
    static String person(String jid) {
        return jid.replaceFirst(":[0-9]+@", "@");
    }

    private ContactCard(ChatWindow w, String of, String shownName) {
        window = w;
        jid = person(of);
        phone = jid.endsWith("@s.whatsapp.net") ? ChatData.digits(jid) : null;
        var known = shownName != null && !shownName.isBlank() ? shownName : People.name(jid);
        name = known != null ? known : phone != null ? "+" + phone : "Unknown person";
        var avatar = new Avatar(96, w.data.pictures);
        avatar.set(name, jid, false);
        var title = new Label(name);
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        title.setWrapText(true);
        grid.setHgap(14);
        grid.setVgap(8);
        note.setWrapText(true);
        facts = ContactFacts.of(phone, People.addressBook(jid), null);
        fill();
        var buttons = new HBox(8, button("Copy number  F2", this::copyNumber), button("Copy all  F3", this::copyAll),
                button("Message  F4", this::message), button("Close  Esc", stage::close));
        var root = new VBox(14, avatar, title, grid, note, buttons);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(20));
        root.setStyle(Theme.css(w.hub.colour()));
        var scene = new Scene(root, 480, 440);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        stage.initOwner(w.stage);
        stage.setTitle("Contact info");
        stage.setScene(scene);
        chatsgate.whatsappfx.ui.Popups.closeWith(stage);
        stage.setOnHidden(e -> stage.setScene(null));
        ask();
    }

    private static Button button(String text, Runnable run) {
        var b = new Button(text);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setFocusTraversable(false);
        b.setOnAction(e -> run.run());
        return b;
    }

    private void key(KeyEvent e) {
        if (e.getCode() == KeyCode.ESCAPE) stage.close();
        else if (e.getCode() == KeyCode.F2) copyNumber();
        else if (e.getCode() == KeyCode.F3) copyAll();
        else if (e.getCode() == KeyCode.F4) message();
        else return;
        e.consume();
    }

    private void fill() {
        grid.getChildren().clear();
        var row = 0;
        for (var f : facts.entrySet()) {
            var label = new Label(f.getKey());
            label.setStyle("-fx-opacity: 0.7;");
            label.setMinWidth(Region.USE_PREF_SIZE);
            var value = new Label(f.getValue());
            value.setWrapText(true);
            grid.addRow(row++, label, value);
        }
    }

    private void ask() {
        window.data.io.submit(() -> {
            JsonObject info = null;
            String failed = null;
            try {
                var reply = window.hub.connector.call("contact.info", Map.of("jid", jid), 30);
                if (reply.get("ok").getAsBoolean()) info = reply.getAsJsonObject("result");
                else failed = reply.get("error").getAsString();
            } catch (Exception e) {
                failed = e.getMessage();
            }
            if (failed != null) Log.warn("contact info not read: " + failed);
            var got = info;
            var why = failed;
            Platform.runLater(() -> {
                facts = ContactFacts.of(phone, People.addressBook(jid, got == null ? null : chatsgate.whatsappfx.core.Json.str(got, "phone")), got);
                fill();
                note.setText(why == null ? "" : "WhatsApp could not be asked (" + why + "). Shown is what is already known here.");
            });
        });
    }

    private void copyNumber() {
        var number = facts.get("Phone");
        if (!number.startsWith("+")) { note.setText("No phone number to copy."); return; }
        MessageMenu.copy(number);
        note.setText("Number copied.");
    }

    private void copyAll() {
        MessageMenu.copy(ContactFacts.text(name, facts));
        note.setText("Copied.");
    }

    private void message() {
        var number = facts.get("Phone");
        stage.close();
        if (window.list.rows.stream().anyMatch(r -> r.jid.equals(jid))) window.goTo(jid);
        else if (number.startsWith("+")) {
            var chat = PhoneMenu.known(window.list.rows, number);
            if (chat != null) window.goTo(chat.jid);
            else window.startChat(number.substring(1));
        } else window.goTo(jid);
    }
}
