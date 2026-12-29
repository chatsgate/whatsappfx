package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.ui.Look;
import chatsgate.whatsappfx.ui.Tips;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import module java.base;

/**
 * One group's info, in the contact card's shape: its picture (a click or F8 opens it in full size), its name, its members (name, number, admin) and, for an admin of the group, adding a person by number and
 * removing a member. WhatsApp decides who may: a number that is not an admin sees the members and nothing else. Adding or
 * removing is seen by everybody in the group, so a removal asks first. Esc closes; Delete removes the chosen member;
 * Enter in the number box adds that number; F6 goes to the number box.
 */
final class GroupCard {

    /** One member as the connector lists it. */
    record Member(String jid, String phone, String name, boolean admin, boolean me) {
        String shown() {
            var who = name != null && !name.isBlank() ? name : phone != null ? "+" + phone : "Unknown member";
            var number = phone != null && (name != null && !name.isBlank()) ? "   +" + phone : "";
            return who + number + (me ? "   (you)" : "") + (admin ? "   admin" : "");
        }
    }

    final ChatWindow window;
    final Stage stage = new Stage();
    final String jid;
    final Label title = new Label(), sub = new Label(), topic = new Label(), note = new Label("Asking WhatsApp …");
    final javafx.collections.ObservableList<Member> people = javafx.collections.FXCollections.observableArrayList();
    final RowList<Member> members = new RowList<>(people, true, v -> new MemberRow());
    final TextField number = new TextField();
    final Button add = new Button(Keys.label("Add", "Enter")), remove = new Button(Keys.label("Remove", "Delete"));
    final HBox adminRow = new HBox(8, number, add, remove);
    boolean iAmAdmin;
    String groupName;
    final CardPicture picture;

    /** FX thread. {@code jid} is the group (ends in @g.us). */
    static void show(ChatWindow w, String jid, String name) {
        new GroupCard(w, jid, name).stage.show();
    }

    GroupCard(ChatWindow w, String jid, String shownName) {
        window = w;
        this.jid = jid;
        groupName = shownName == null || shownName.isBlank() ? "Group" : shownName;
        var avatar = new Avatar(160, w.data.pictures);
        avatar.set(groupName, jid, true);
        title.setText(groupName);
        title.getStyleClass().add("info-title");
        title.setWrapText(true);
        sub.getStyleClass().add("info-dim");
        topic.setWrapText(true);
        topic.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        note.setWrapText(true);
        members.getStyleClass().add("member-list");
        members.placeholder(new Label("No members shown yet."));
        members.setPrefHeight(260);
        keyed(members);
        number.setPromptText("Phone number with its country code, digits only");
        HBox.setHgrow(number, Priority.ALWAYS);
        add.setFocusTraversable(false);
        remove.setFocusTraversable(false);
        add.setOnAction(e -> addNumber());
        remove.setOnAction(e -> removeChosen());
        number.setOnAction(e -> addNumber());
        adminRow.setVisible(false);
        adminRow.managedProperty().bind(adminRow.visibleProperty());
        var head = new VBox(6, avatar, title, sub);
        head.setAlignment(Pos.TOP_CENTER);
        var list = new VBox(members);
        list.getStyleClass().add("info-rows");
        VBox.setVgrow(members, Priority.ALWAYS);
        VBox.setVgrow(list, Priority.ALWAYS);
        var root = new VBox(16, head, topic, list, adminRow, note);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(20));
        root.getStyleClass().add("win-body");
        var framed = Look.bar(stage, root, false);
        var scene = new Scene(framed, 520, 660);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("chat/chat.css"));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        stage.initOwner(w.stage);
        stage.setScene(scene);
        Look.dress(w.hub, stage, framed, () -> "Group info", true);
        stage.setOnHidden(e -> stage.setScene(null));
        ask(null);
        picture = new CardPicture(w, jid, avatar, note, "No picture to open: this group shows none, or WhatsApp could not be asked.");
    }

    private void key(KeyEvent e) {
        if (e.getCode() == KeyCode.ESCAPE) stage.close();
        else if (e.getCode() == KeyCode.F6 && iAmAdmin) number.requestFocus();
        else if (e.getCode() == KeyCode.F8) picture.open();
        else if (e.getCode() == KeyCode.DELETE && !number.isFocused() && iAmAdmin) removeChosen();
        else return;
        e.consume();
    }

    /** Reads the group from WhatsApp and shows it; also after every change, so what is shown is what WhatsApp holds. */
    private void ask(String after) {
        window.data.io.submit(() -> {
            JsonObject info = null;
            String failed = null;
            try {
                var reply = window.hub.connector.call("group.info", Map.of("jid", jid), 30);
                if (reply.get("ok").getAsBoolean()) info = reply.getAsJsonObject("result");
                else failed = reply.get("error").getAsString();
            } catch (Exception e) {
                failed = e.getMessage();
            }
            if (failed != null) Log.warn("group info not read: " + failed);
            var got = info;
            var why = failed;
            Platform.runLater(() -> {
                if (got == null) { note.setText(after != null ? after + " (the list could not be read again: " + why + ")" : "WhatsApp could not be asked (" + why + ")."); return; }
                fill(got);
                if (after != null) note.setText(after);
            });
        });
    }

    void fill(JsonObject info) {
        var name = Json.str(info, "name");
        if (name != null && !name.isBlank()) { groupName = name; title.setText(name); }
        var text = Json.str(info, "topic");
        topic.setText(text == null ? "" : text);
        topic.setVisible(text != null && !text.isBlank());
        topic.managedProperty().bind(topic.visibleProperty());
        var list = new ArrayList<Member>();
        JsonArray arr = info.has("members") ? info.getAsJsonArray("members") : new JsonArray();
        for (var el : arr) {
            var m = el.getAsJsonObject();
            list.add(new Member(Json.str(m, "jid"), Json.str(m, "phone"), Json.str(m, "name"),
                    Boolean.TRUE.equals(Json.bool(m, "admin")), Boolean.TRUE.equals(Json.bool(m, "me"))));
        }
        // admins first, then by name, so the people who can change the group are on top
        list.sort(Comparator.comparing((Member m) -> !m.admin()).thenComparing(m -> m.shown().toLowerCase(Locale.ROOT)));
        people.setAll(list);
        members.select(-1); // the one chosen before is not taken for whoever stands there now
        sub.setText(list.size() + (list.size() == 1 ? " member" : " members"));
        iAmAdmin = Boolean.TRUE.equals(Json.bool(info, "iAmAdmin"));
        adminRow.setVisible(iAmAdmin);
        note.setText(iAmAdmin ? "" : "Only an admin of the group can add or remove people, and this number is not one.");
    }

    /** The keys a list of JavaFX brings: without them a member could be chosen with the mouse only. */
    static <T> void keyed(RowList<T> list) {
        list.setFocusTraversable(true);
        list.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> list.requestFocus());
        list.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            var last = list.items.size() - 1;
            var at = list.selectedIndex();
            var to = switch (e.getCode()) {
                case DOWN -> at + 1;
                case UP -> at - 1;
                case HOME -> 0;
                case END -> last;
                case PAGE_DOWN -> at + 8;
                case PAGE_UP -> at - 8;
                default -> Integer.MIN_VALUE;
            };
            if (to == Integer.MIN_VALUE || last < 0) return;
            list.select(Math.clamp(to, 0, last));
            list.reveal(list.selectedIndex());
            e.consume();
        });
    }

    private static final class MemberRow extends Row<Member> {
        private final Label text = new Label();

        @Override void show(Member m) {
            if (m != null) text.setText(m.shown());
            setGraphic(m == null ? null : text);
        }
    }

    private void addNumber() {
        var digits = number.getText().replaceAll("[^0-9]", "");
        if (digits.length() < 7 || digits.length() > 15) { note.setText("Type the number with its country code, digits only (7 to 15 digits)."); return; }
        change("add", List.of(), List.of(digits), "+" + digits);
    }

    private void removeChosen() {
        var m = members.selected();
        if (m == null) { note.setText("Choose a member to remove first."); return; }
        if (m.me()) { note.setText("To leave the group use WhatsApp on the phone."); return; }
        if (!confirmRemove(m)) return;
        change("remove", List.of(m.jid()), List.of(), m.shown().strip());
    }

    private boolean confirmRemove(Member m) {
        return chatsgate.whatsappfx.ui.Ask.over(stage, "Remove from group").head("Remove " + m.shown().strip() + " from “" + groupName + "”?")
                .text("Everyone in the group is told that they were removed.").danger("Remove").confirmed();
    }

    /** One write to the group, then the list is read again. Nothing is shown as done until WhatsApp has answered for each person. */
    private void change(String action, List<String> jids, List<String> numbers, String who) {
        note.setText(("add".equals(action) ? "Adding " : "Removing ") + who + " …");
        add.setDisable(true);
        remove.setDisable(true);
        window.data.io.submit(() -> {
            String message;
            try {
                var args = new LinkedHashMap<String, Object>();
                args.put("jid", jid);
                args.put("action", action);
                args.put("jids", jids);
                args.put("numbers", numbers);
                var reply = window.hub.connector.call("group.members", args, 90);
                message = reply.get("ok").getAsBoolean() ? outcome(action, who, reply.getAsJsonObject("result")) : "Not done: " + reply.get("error").getAsString();
            } catch (Exception e) {
                message = "Not done: " + e.getMessage();
            }
            var shown = message;
            Platform.runLater(() -> {
                add.setDisable(false);
                remove.setDisable(false);
                if (shown.startsWith("Done")) number.clear();
                ask(shown);
            });
        });
    }

    static String outcome(String action, String who, JsonObject result) {
        var out = new StringJoiner(" ");
        var results = result.has("results") ? result.getAsJsonArray("results") : new JsonArray();
        var failed = false;
        for (var el : results) {
            var code = Json.num(el.getAsJsonObject(), "error");
            if (code != null && code != 0) { failed = true; out.add(reason(code.intValue(), who)); }
        }
        if (result.has("notOnWhatsApp") && result.getAsJsonArray("notOnWhatsApp").size() > 0) {
            failed = true;
            out.add(who + " is not on WhatsApp.");
        }
        if (!failed) return "Done: " + who + ("add".equals(action) ? " was added." : " was removed.");
        return "Not done. " + out;
    }

    private static String reason(int code, String who) {
        return switch (code) {
            case 403 -> who + " could not be added directly (their privacy settings need an invitation, or they must be a contact).";
            case 408 -> who + " left the group recently and cannot be added yet.";
            case 409 -> who + " is already in the group.";
            case 401, 404 -> who + " is not in the group.";
            default -> "WhatsApp refused for " + who + " (code " + code + ").";
        };
    }
}
