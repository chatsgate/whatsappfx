package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Contacts;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.ui.Look;
import chatsgate.whatsappfx.ui.Tips;
import com.google.gson.JsonObject;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import module java.base;

/**
 * One person's card: picture, number, the names known and the about line, with copy, "message", saving or renaming on the phone and
 * a private note kept on this computer. F2 copies the number, F3 everything, F4 opens the chat, F5 saves or renames, F6 goes to the
 * note, F7 calls, F8 opens the picture in its full size, Esc closes (or leaves the name).
 */
final class ContactCard {

    final ChatWindow window;
    final Stage stage = new Stage();
    final String jid, name, phone;
    final GridPane grid = new GridPane();
    final Label note = new Label("Asking WhatsApp …");
    final Label title = new Label(), number = new Label();
    final Avatar avatar;
    /** The full-size picture on disk, once fetched. */
    java.nio.file.Path picture;
    final TextField newName = new TextField();
    final HBox naming = new HBox(8, newName, button("Save on the phone", "Enter", this::save), button("Cancel", "Esc", this::stopNaming));
    final Button save = button("", "F5", this::startNaming);
    final TextArea notes = new TextArea();
    final PauseTransition typed = new PauseTransition(Duration.millis(800));
    String kept = "";
    Map<String, String> facts;

    /** FX thread. {@code jid} is the person (never a group); {@code shownName} may be null. */
    static void show(ChatWindow w, String jid, String shownName) {
        new ContactCard(w, jid, shownName).stage.show();
    }

    /** The jid without its device part: "123:4@lid" is the person "123@lid". */
    static String person(String jid) {
        return jid.replaceFirst(":[0-9]+@", "@");
    }

    ContactCard(ChatWindow w, String of, String shownName) {
        window = w;
        jid = person(of);
        phone = jid.endsWith("@s.whatsapp.net") ? ChatData.digits(jid) : null;
        var known = shownName != null && !shownName.isBlank() ? shownName : People.name(jid);
        name = known != null ? known : phone != null ? "+" + phone : "Unknown person";
        avatar = new Avatar(160, w.data.pictures);
        avatar.set(name, jid, false);
        avatar.getStyleClass().add("info-picture");
        avatar.setOnMouseClicked(e -> openPicture());
        Tips.on(avatar, "Open the picture in its full size", "F8");
        number.getStyleClass().add("info-dim");
        number.setText(phone != null ? "+" + phone : "");
        title.setText(name);
        title.getStyleClass().add("info-title");
        title.setWrapText(true);
        grid.setHgap(14);
        grid.setVgap(8);
        note.setWrapText(true);
        facts = ContactFacts.of(phone, People.addressBook(jid), null);
        fill();
        newName.setPromptText("First and last name");
        newName.setOnAction(e -> save());
        HBox.setHgrow(newName, Priority.ALWAYS);
        stopNaming();
        kept = w.hub.notes.of(addresses());
        notes.setText(kept);
        notes.setPromptText("Your own notes on this person. Nobody else sees them.");
        notes.setWrapText(true);
        notes.setPrefRowCount(4);
        typed.setOnFinished(e -> keepNotes());
        notes.textProperty().addListener((o, was, now) -> typed.playFromStart());
        var notesTitle = new Label(Keys.label("Notes, only on this computer", "F6"));
        notesTitle.getStyleClass().add("info-dim");
        var notesBox = new VBox(6, notesTitle, notes);
        var actions = new HBox(28, action("chat", "Message", "F4", this::message));
        if (!"off".equals(w.hub.config.callsMode()) && !w.hub.archive()) actions.getChildren().add(action("call", "Call", "F7", this::call));
        actions.getChildren().add(action("copy", "Copy number", "F2", this::copyNumber));
        actions.setAlignment(Pos.CENTER);
        var more = new HBox(8, save, button("Copy all", "F3", this::copyAll));
        more.setAlignment(Pos.CENTER_LEFT);
        var head = new VBox(6, avatar, title, number);
        head.setAlignment(Pos.TOP_CENTER);
        grid.getStyleClass().add("info-rows");
        var root = new VBox(16, head, actions, naming, grid, more, notesBox, note);
        root.setAlignment(Pos.TOP_CENTER);
        root.setFocusTraversable(true);
        stage.setOnShown(e -> root.requestFocus()); // not the note: a key pressed by habit would be written into it
        root.setPadding(new Insets(20));
        root.getStyleClass().add("win-body");
        var framed = Look.bar(stage, root, false);
        var scene = new Scene(framed, 520, 700);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("chat/chat.css"));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        stage.initOwner(w.stage);
        stage.setScene(scene);
        Look.dress(w.hub, stage, framed, () -> "Contact info", true);
        stage.setOnHidden(e -> {
            typed.stop();
            keepNotes();
            stage.setScene(null);
        });
        ask();
        fetchPicture(false);
    }

    /** A round action with its word under it, as WhatsApp's own contact card has them. */
    private static VBox action(String icon, String word, String key, Runnable run) {
        var disc = Icons.button(icon, 22, "ink-text", Keys.tip(word, key));
        disc.getStyleClass().add("round-action");
        disc.setMinSize(48, 48);
        disc.setPrefSize(48, 48);
        disc.setMaxSize(48, 48);
        disc.setOnMouseClicked(e -> run.run());
        var l = new Label(Keys.label(word, key));
        l.getStyleClass().add("info-dim");
        var box = new VBox(6, disc, l);
        box.setAlignment(Pos.TOP_CENTER);
        return box;
    }

    /** Opens the chat and places the call from there, as F7 in a chat does. */
    private void call() {
        message();
        window.placeCall();
    }

    /**
     * The picture as large as WhatsApp keeps it: fetched once when the card opens to show it sharp, and on a click opened in the
     * program the system uses for pictures. With no larger one, the small one that is on disk is opened.
     */
    private void fetchPicture(boolean open) {
        window.data.io.submit(() -> {
            var path = "";
            try {
                var reply = window.hub.connector.call("profile.picture", Map.of("jid", jid, "full", true), 60);
                if (reply.get("ok").getAsBoolean() && reply.getAsJsonObject("result").has("path")) path = reply.getAsJsonObject("result").get("path").getAsString();
            } catch (Exception e) {
                Log.warn("full picture not read: " + e.getMessage());
            }
            var file = path.isEmpty() ? null : java.nio.file.Path.of(path);
            var img = file == null || !java.nio.file.Files.isRegularFile(file) ? null : new javafx.scene.image.Image(file.toUri().toString(), 480, 480, true, true, false);
            Platform.runLater(() -> {
                if (img != null && !img.isError()) { picture = file; avatar.sharper(img); }
                if (!open) return;
                if (picture != null) chatsgate.whatsappfx.ui.open.Opener.open(window.hub.config, picture, t -> Platform.runLater(() -> note.setText(t)));
                else note.setText("No picture to open: this person shows none, or WhatsApp could not be asked.");
            });
        });
    }

    private void openPicture() {
        if (picture != null) chatsgate.whatsappfx.ui.open.Opener.open(window.hub.config, picture, t -> Platform.runLater(() -> note.setText(t)));
        else fetchPicture(true);
    }

    private static Button button(String text, String key, Runnable run) {
        var b = new Button(Keys.label(text, key));
        b.setTooltip(Tips.of(Keys.tip(text, key)));
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setFocusTraversable(false);
        b.setOnAction(e -> run.run());
        return b;
    }

    private void key(KeyEvent e) {
        if (e.getCode() == KeyCode.ESCAPE && naming.isVisible()) stopNaming();
        else if (e.getCode() == KeyCode.ESCAPE) stage.close();
        else if (e.getCode() == KeyCode.F2) copyNumber();
        else if (e.getCode() == KeyCode.F3) copyAll();
        else if (e.getCode() == KeyCode.F4) message();
        else if (e.getCode() == KeyCode.F5) startNaming();
        else if (e.getCode() == KeyCode.F6) notes.requestFocus();
        else if (e.getCode() == KeyCode.F7 && !"off".equals(window.hub.config.callsMode()) && !window.hub.archive()) call();
        else if (e.getCode() == KeyCode.F8) openPicture();
        else return;
        e.consume();
    }

    /** Every address known for the person, the phone number first. */
    private String[] addresses() {
        var number = facts == null ? null : facts.get("Phone");
        return new String[]{number != null && number.startsWith("+") ? number.substring(1) + "@s.whatsapp.net" : null, jid};
    }

    private void startNaming() {
        if (window.hub.archive()) { note.setText("An imported archive is not linked to WhatsApp: nothing can be saved to a phone."); return; }
        if (!facts.get("Phone").startsWith("+")) { note.setText("This person's number is not known, and WhatsApp saves contacts by number."); return; }
        var now = facts.get(ContactFacts.SAVED);
        newName.setText(now != null ? now : Objects.requireNonNullElse(facts.get(ContactFacts.OWN), ""));
        naming.setVisible(true);
        naming.setManaged(true);
        newName.requestFocus();
        newName.selectAll();
    }

    private void stopNaming() {
        naming.setVisible(false);
        naming.setManaged(false);
    }

    private void save() {
        String clean;
        try {
            clean = Contacts.clean(newName.getText());
        } catch (IllegalArgumentException e) {
            note.setText(e.getMessage());
            return;
        }
        note.setText("Saving on the phone …");
        naming.setDisable(true);
        var to = addresses();
        window.data.io.submit(() -> {
            String failed = null;
            try {
                Contacts.save(window.hub, to[0], clean);
            } catch (Exception e) {
                failed = e.getMessage();
                Log.warn("contact not saved: " + failed);
            }
            var why = failed;
            Platform.runLater(() -> {
                naming.setDisable(false);
                if (why != null) { note.setText("Not saved: " + why); return; }
                People.saved(clean, to);
                facts.put(ContactFacts.SAVED, clean);
                fill();
                stopNaming();
                var google = People.addressBook(to[0], jid);
                title.setText(google != null ? google : clean);
                note.setText(google != null && !google.equals(clean) ? "Saved on the phone. Shown here is still the name in your Google contacts, which goes first."
                        : "Saved. The phone and your other linked devices get the name too.");
            });
        });
    }

    private void keepNotes() {
        var now = notes.getText() == null ? "" : notes.getText().strip();
        if (now.equals(kept)) return;
        try {
            window.hub.notes.set(now, addresses());
            kept = now;
        } catch (IOException e) {
            Log.warn("note on a contact not kept: " + e.getMessage());
            note.setText("The note could not be kept: " + e.getMessage());
        }
    }

    private void fill() {
        save.setText(Keys.label(facts.get(ContactFacts.SAVED) == null ? "Save contact" : "Rename", "F5"));
        save.getTooltip().setText(Keys.tip(facts.get(ContactFacts.SAVED) == null ? "Save contact" : "Rename", "F5"));
        grid.getChildren().clear();
        var row = 0;
        for (var f : facts.entrySet()) {
            var label = new Label(f.getKey());
            label.getStyleClass().add("info-dim");
            label.setMinWidth(Region.USE_PREF_SIZE);
            var value = new Label(f.getValue());
            value.setWrapText(true);
            if ("Phone".equals(f.getKey())) number.setText(f.getValue());
            var same = number.getText().equals(title.getText());
            number.setVisible(!same);
            number.setManaged(!same);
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
                var there = window.hub.notes.of(addresses()); // now that the number is known, a note filed under it
                if (!there.isEmpty() && !there.equals(kept)) {
                    var typing = notes.getText().strip();
                    kept = there;
                    notes.setText(typing.isEmpty() ? there : there + "\n" + typing);
                }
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
        if (window.list.rows.stream().anyMatch(r -> r.is(jid))) window.goTo(jid);
        else if (number.startsWith("+")) {
            var chat = PhoneMenu.known(window.list.rows, number);
            if (chat != null) window.goTo(chat.jid);
            else window.startChat(number.substring(1));
        } else window.goTo(jid);
    }
}
