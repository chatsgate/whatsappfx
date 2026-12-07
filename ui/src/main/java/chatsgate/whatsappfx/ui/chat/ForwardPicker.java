package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.forward.Forwards;
import chatsgate.whatsappfx.daemon.forward.Item;
import chatsgate.whatsappfx.ui.Look;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import module java.base;

/**
 * "Forward to" (PRP 001A): a small window over the chats window, as WhatsApp asks. The chats, most recent first, with their
 * pictures; the search box takes the letters, Down goes into the list, where the arrows move and Space ticks a chat (a click
 * too), up to five, or one for a message already forwarded many times. Enter forwards, Esc clears the search and then cancels.
 * Then the same window shows each chat's progress and what failed and why ({@link ForwardRun}).
 */
final class ForwardPicker {

    final ChatWindow w;
    final List<Item> items;
    final int max;
    final Stage stage = new Stage();
    final TextField search = new TextField();
    final javafx.collections.ObservableList<ChatRow> all;
    final FilteredList<ChatRow> shown;
    final ListView<ChatRow> view;
    final Set<String> picked = new LinkedHashSet<>();
    final SimpleIntegerProperty version = new SimpleIntegerProperty();
    final Label names = new Label(), count = new Label(), note = new Label();
    final HBox foot = new HBox(12);
    final VBox root, body;
    final PickKeys keys = new PickKeys(this);
    ForwardRun run;

    /** Reads the ticked messages as they will go (off the FX thread), then asks where to. */
    static void open(ChatWindow w, List<Msg> msgs) {
        var chat = w.pane.jid;
        var ids = msgs.stream().map(Msg::id).toList();
        var chats = List.copyOf(w.list.rows);
        w.data.io.submit(() -> {
            var items = Forwards.read(w.hub, chat, ids);
            Platform.runLater(() -> { if (ChatWindow.current(w.hub) == w) new ForwardPicker(w, items, chats).show(); });
        });
    }

    ForwardPicker(ChatWindow w, List<Item> items, List<ChatRow> chats) {
        this.w = w;
        this.items = items;
        this.max = Forwards.maxChats(items);
        all = FXCollections.observableArrayList(chats);
        shown = new FilteredList<>(all);
        view = new ListView<>(shown);
        view.getStyleClass().add("fwd-list");
        view.setFocusTraversable(false);
        view.setCellFactory(v -> new PickCell(this));
        view.setPlaceholder(new Label("No chat by that name"));
        VBox.setVgrow(view, Priority.ALWAYS);
        search.setPromptText("Search name or number");
        search.getStyleClass().add("search-box");
        search.textProperty().addListener((o, was, now) -> filter(now));
        var head = new Label(title());
        head.getStyleClass().add("fwd-head");
        var refused = items.stream().filter(i -> i.refused() != null).toList();
        var warn = new Label(refused.isEmpty() ? "" : refused.size() + (refused.size() == 1 ? " of them cannot go: " : " of them cannot go, as: ") + refused.getFirst().refused());
        warn.getStyleClass().add("fwd-warn");
        warn.setWrapText(true);
        Selection.show(warn, !refused.isEmpty());
        var section = new Label("Recent chats");
        section.getStyleClass().add("fwd-section");
        body = new VBox(8, FwdIcons.search(search), section, view);
        VBox.setVgrow(body, Priority.ALWAYS);
        root = new VBox(10, head, warn, body, foot(), note);
        root.getStyleClass().addAll("wa-root", "fwd-root");
        root.setPadding(new Insets(16, 18, 12, 18));
        note.getStyleClass().add("fwd-note");
        hint();
        update();
    }

    String title() {
        var n = items.size();
        return "Forward " + (n == 1 ? "1 message" : n + " messages") + " to";
    }

    HBox foot() {
        names.getStyleClass().add("fwd-names");
        names.setMinWidth(0);
        names.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(names, Priority.ALWAYS);
        count.getStyleClass().add("fwd-count");
        count.setMinWidth(Region.USE_PREF_SIZE);
        foot.getChildren().setAll(names, count, FwdIcons.go(FwdIcons.FORWARD, "Forward", "Enter", this::send));
        foot.setAlignment(Pos.CENTER_LEFT);
        foot.getStyleClass().add("fwd-foot");
        return foot;
    }

    /** While it sends the button goes; once done it comes back as Close. */
    void button(boolean close) {
        foot.getChildren().set(2, close ? FwdIcons.go(null, "Close", "Enter", stage::close) : new Region());
    }

    void show() {
        var scene = new Scene(root, 460, 640);
        scene.getStylesheets().add(ChatWindow.class.getResource("chat.css").toExternalForm());
        scene.getStylesheets().add(ChatWindow.class.getResource("forward.css").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, keys::pressed);
        view.addEventFilter(KeyEvent.KEY_TYPED, keys::typedInList);
        stage.setScene(scene);
        stage.initOwner(w.stage);
        stage.initModality(Modality.WINDOW_MODAL);
        Look.dress(w.hub, stage, root, this::title, true);
        stage.show();
        search.requestFocus();
        if (!shown.isEmpty()) view.getSelectionModel().select(0);
    }

    void filter(String text) {
        var t = text == null ? "" : text.strip();
        shown.setPredicate(r -> t.isEmpty() || r.matches(t));
        if (!shown.isEmpty()) view.getSelectionModel().select(0);
    }

    void toggle(ChatRow r) {
        if (r == null || run != null) return;
        if (!picked.remove(r.jid)) {
            if (picked.size() >= max) {
                say(max == 1 ? "A message forwarded many times goes to one chat at a time, as in WhatsApp" : "Up to " + max + " chats at a time, as in WhatsApp");
                return;
            }
            picked.add(r.jid);
            if (!search.getText().isEmpty()) { search.clear(); search.requestFocus(); }
            var i = shown.indexOf(r);
            if (i >= 0) keys.cursor(i);
        }
        update();
    }

    void update() {
        var byJid = new HashMap<String, String>();
        for (var r : all) byJid.put(r.jid, r.name);
        names.setText(picked.isEmpty() ? "No chat ticked yet" : String.join(", ", picked.stream().map(j -> byJid.getOrDefault(j, j)).toList()));
        count.setText(picked.size() + " of " + max);
        version.set(version.get() + 1);
        hint();
    }

    void hint() {
        note.setText("Down: into the list   Space ticks   Enter forwards   Esc cancels");
    }

    void say(String text) {
        note.setText(text);
    }

    List<ChatRow> targets() {
        return picked.stream().map(j -> all.stream().filter(r -> r.jid.equals(j)).findFirst().orElse(null)).filter(Objects::nonNull).toList();
    }

    void send() {
        if (run != null) return;
        if (picked.isEmpty()) { say("Tick a chat first: Space or a click"); return; }
        if (items.stream().allMatch(i -> i.refused() != null)) { say("None of these messages can be forwarded"); return; }
        run = new ForwardRun(this, targets());
        body.getChildren().setAll(run.node);
        button(false);
        w.pane.select.end();
        run.start();
    }
}
