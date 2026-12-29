package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.theme.Scale;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import chatsgate.whatsappfx.ui.compose.Compose;

import java.util.ArrayList;
import java.util.Objects;

/** The right pane: the open chat's header, its messages, and the compose box. */
final class MessagePane {

    final ChatData data;
    final ObservableList<Msg> items = FXCollections.observableArrayList();
    final RowList<Msg> view = new RowList<>(items, false, v -> new MessageCell(this));
    /** Keeps the newest message in view until the person scrolls away. */
    final EndHold end = new EndHold(view);
    /** Behind the messages and the write box: the wallpaper (drawn in code, no CSS on it, so the background set here holds). */
    final VBox wall = new VBox();
    /** The messages from the keyboard, and ticking them to forward (PRP 001A); its bar takes the write box's place. */
    final Selection select = new Selection(this);
    final Avatar avatar;
    final OneLine title = new OneLine(22);
    final Label sub = new Label();
    /** The write box: prosefx's editor with dictation, or the plain text box when that cannot start (PRP 0012). */
    final Compose compose;
    /** "Replying to …" or "Editing …" over the write box, while one of those is under way. */
    final Label context = new Label();
    /** The right end of the header: calls and search (dim), then the menu button ChatWindow adds. */
    final HBox tools = new HBox(2);
    /** Files waiting to be sent; the card sits above the write box. */
    final Attach attach = new Attach();
    /** The emoji panel over the write box (F12, or the smiley in the pill; PRP 0016). */
    final EmojiPicker emoji;
    /** Show pictures: the bar over the messages and the downloads behind it (Shift+F8; PRP 0019). */
    final ShowPictures show;
    /** Search inside this chat: the bar over the messages (PRP 0027). */
    final ChatFind find = new ChatFind(this);
    /** Opens the file chooser; set by ChatWindow. */
    Runnable onAttach;
    /** Sends what is in the write box; set by ChatWindow. */
    Runnable onSend;
    /** The header's picture and name: this person's contact info; set by ChatWindow. */
    Runnable onInfo;
    /** Calls the open chat; set by ChatWindow. */
    Runnable onCall;
    /** The microphone at the end of the pill: records a voice message; set by ChatWindow (PRP 0017). */
    Runnable onVoice;
    /** The pill while a voice message is recorded, and whether it is. */
    final VoiceBar voiceBar = new VoiceBar();
    final javafx.beans.property.BooleanProperty voiceOn = new javafx.beans.property.SimpleBooleanProperty();
    final HBox pill;
    /** The window is gone: nobody waits for a picture any more. */
    volatile boolean closed;
    final VBox node;
    String jid;
    /** Every address of the open chat's person ({@link ChatRow#jids}). */
    java.util.List<String> jids = java.util.List.of();
    /** The phone number of the open chat, digits only; null for a group, or a LID with no number known. */
    String phone;
    boolean group;
    /** The open chat's shown name. */
    String name;

    MessagePane(ChatData data) {
        this.data = data;
        this.avatar = new Avatar(40, data.pictures);
        view.getStyleClass().add("msg-list");
        view.setFocusTraversable(false);
        // a press in the list ends the selected words (a right click keeps them for the menu); Ctrl+C or Cmd+C copies them
        view.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> { if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) TextSelect.clearActive(); });
        view.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> { if (TextSelect.copyKey(e)) e.consume(); });
        view.placeholder(new Label("Choose a chat on the left"));
        avatar.setVisible(false);
        sub.getStyleClass().add("chat-sub");
        var names = new VBox(1, title, sub);
        names.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(names, Priority.ALWAYS);
        for (var n : new javafx.scene.Node[]{avatar, names}) {
            n.setCursor(javafx.scene.Cursor.HAND);
            n.setOnMouseClicked(e -> { if (jid != null && onInfo != null) onInfo.run(); });
        }
        var header = new HBox(12, avatar, names, tools);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 16, 8, 16));
        header.getStyleClass().add("chat-header");
        tools.setAlignment(Pos.CENTER_RIGHT);
        // Calls, in-chat search and attachments are not features of this app yet: they are drawn dim, with a tooltip saying so.
        // Calls are not supported: struck through, dimmed, and the tooltip says so. Search in a chat is not there yet.
        // With calls on, the phone is live (F7); video stays struck through until it is built.
        var calls = !"off".equals(data.hub.config.callsMode());
        tools.getChildren().add(Icons.crossed(Icons.button("video", 22, "ink-muted", calls ? "Video calls are not supported in WhatsappFx yet" : "Calls are not supported in WhatsappFx")));
        if (calls) {
            var call = Icons.button("call", 22, "ink-muted", "Voice call (F7)");
            call.setOnMouseClicked(e -> { if (onCall != null) onCall.run(); });
            tools.getChildren().add(call);
        } else {
            tools.getChildren().add(Icons.crossed(Icons.button("call", 22, "ink-muted", "Calls are not supported in WhatsappFx")));
        }
        var glass = Icons.button("search", 22, "ink-muted", "Search in this chat (" + ChatFind.KEY + ")");
        glass.setOnMouseClicked(e -> { if (jid != null) find.show(); });
        tools.getChildren().add(glass);

        compose = Compose.create(chatsgate.whatsappfx.ui.theme.Theme.roles(data.hub.colour()), chatsgate.whatsappfx.ui.theme.Theme.dark());
        var field = compose.node();
        HBox.setHgrow(field, Priority.ALWAYS);
        var send = Icons.button("send", 22, "ink-accent", "Send (Enter)");
        send.setOnMouseClicked(e -> { if (onSend != null) onSend.run(); });
        var mic = Icons.button("mic", 22, "ink-muted", "Voice message (Shift+F3): speak, then Enter sends it and Esc deletes it");
        mic.setOnMouseClicked(e -> { if (onVoice != null) onVoice.run(); });
        var action = new javafx.scene.layout.StackPane(mic, send);
        var empty = javafx.beans.binding.BooleanExpression.booleanExpression(compose.empty());
        // Send whenever there is something to send or to stop: text, dictation under way, files waiting, a voice message; else the microphone
        var sends = empty.not().or(compose.dictating()).or(attach.bar.visibleProperty()).or(voiceOn);
        send.visibleProperty().bind(sends);
        mic.visibleProperty().bind(sends.not());
        var attachButton = Icons.button("attach", 22, "ink-muted", "Attach files (F6). You can also paste a picture or files, or drop them here.");
        attachButton.setOnMouseClicked(e -> { if (onAttach != null) onAttach.run(); });
        emoji = new EmojiPicker(compose::insert);
        emoji.close();
        var emojiButton = Icons.button("emoji", 22, "ink-muted", "Emoji (F12)");
        emojiButton.setOnMouseClicked(e -> toggleEmoji());
        pill = new HBox(2, attachButton, emojiButton, field, voiceBar.node, action);
        pill.setAlignment(compose.tools() == null ? Pos.CENTER_LEFT : Pos.BOTTOM_LEFT);
        pill.setFillHeight(compose.tools() == null); // as the editor grows, the icons stay on its last line, as in WhatsApp
        pill.getStyleClass().add("write-pill");
        var write = new VBox(4);
        write.getChildren().add(pill);
        // under the box, not over it: there it stood between the newest message and the reply (PRP 0024)
        if (compose.tools() != null) write.getChildren().add(compose.tools());
        write.setPadding(new Insets(8, 16, compose.tools() == null ? 12 : 6, 16));
        write.getStyleClass().add("write-area");

        VBox.setVgrow(view, Priority.ALWAYS);
        view.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> { if (e.getDeltaY() > 0) nearTop(); });
        view.glide.moved = () -> { end.look(); if (view.glide.left < 0) nearTop(); };
        context.getStyleClass().add("context-bar");
        context.setMaxWidth(Double.MAX_VALUE);
        context.setPadding(new Insets(6, 16, 6, 16));
        showContext(null);
        show = new ShowPictures(this);
        // the messages and the write pill float on the wallpaper, as in WhatsApp
        wall.getChildren().addAll(find.node, show.bar.node, view, context, attach.bar, emoji, write);
        wall.getChildren().add(select.bar);
        VBox.setVgrow(wall, Priority.ALWAYS);
        node = new VBox(header, wall);
        node.getStyleClass().add("chat-pane");
        node.setMinWidth(380);
        paintWall();
    }

    /** The wall colour and our doodles, in the current theme; again on every switch (ChatWindow.redressed). */
    void paintWall() {
        var r = chatsgate.whatsappfx.ui.theme.Theme.roles(data.hub.colour());
        wall.setBackground(Doodle.background(javafx.scene.paint.Color.web(r.get("wall")), javafx.scene.paint.Color.web(r.get("doodle"))));
    }

    /** F12 and the smiley: the emoji panel opens (its search box takes the keys) or closes (back to the write box). */
    void toggleEmoji() {
        if (emoji.isOpen()) { emoji.close(); compose.focus(); }
        else emoji.open();
    }

    /** While a voice message is recorded the pill holds its bar in place of the clip, the smiley and the box; the tools row is off. */
    void voice(boolean on) {
        var action = pill.getChildren().getLast();
        for (var n : pill.getChildren()) if (n != voiceBar.node && n != action) { n.setVisible(!on); n.setManaged(!on); }
        voiceBar.show(on);
        if (compose.tools() != null) compose.tools().setDisable(on);
        voiceOn.set(on);
        if (on) { if (emoji.isOpen()) emoji.close(); voiceBar.node.requestFocus(); }
    }

    static javafx.scene.Node dim(javafx.scene.Node n) {
        n.setOpacity(0.55);
        return n;
    }

    void open(ChatRow row) {
        select.end();
        find.reset();
        jid = row.jid;
        jids = row.jids;
        avatar.setVisible(true);
        group = row.group;
        header(row);
        items.clear();
        show.open(jid);
        load(jid);
    }

    private void header(ChatRow row) {
        phone = row.group ? null : row.phone;
        name = row.name;
        avatar.set(row.name, row.jid, row.group);
        title.set(row.name, Scale.TITLE);
        sub.setText(row.group ? "group" : row.phone == null ? "" : "+" + row.phone);
    }

    /** Whether this address, of either kind, is the open chat. */
    boolean shows(String address) {
        return address != null && jids.contains(address);
    }

    /** The open chat as the list now has it: its name was learnt, or its person's other address, whose messages belong here too. */
    void same(ChatRow row) {
        var joined = !row.jid.equals(jid) || !row.jids.equals(jids);
        jid = row.jid;
        jids = row.jids;
        show.jid = jid;
        if (!Objects.equals(name, row.name) || !Objects.equals(phone, row.group ? null : row.phone)) header(row);
        if (joined) newer();
    }

    /** The newest page again: after a send, or F5. */
    void load(String forJid) {
        if (forJid == null) return;
        data.io.submit(() -> {
            var page = data.messages(forJid, null);
            Platform.runLater(() -> {
                if (!shows(forJid)) return;
                items.setAll(Times.layout(page));
                end.hold();
            });
        });
    }

    /**
     * What arrived since the newest shown, appended so older pages fetched with F8 stay; a message of the newest page that changed
     * (a reaction, an edit, a delete, a call that ended) is redrawn; the "sending…" stand-ins go once the real messages are in.
     * Scrolls down only if the last message was in view.
     */
    void newer() {
        if (jid == null || find.away()) return;
        var forJid = jid;
        data.io.submit(() -> {
            var page = data.messages(forJid, null);
            Platform.runLater(() -> {
                if (!shows(forJid)) return;
                var fresh = new java.util.LinkedHashMap<String, Msg>();
                for (var m : page) fresh.put(m.id(), m);
                var all = new ArrayList<Msg>();
                for (var m : Albums.flat(items)) {
                    if (m.id() == null) continue;
                    var now = fresh.remove(m.id());
                    all.add(now != null ? now : m);
                }
                all.addAll(fresh.values());
                all.sort(java.util.Comparator.comparingLong(Msg::ts));
                var laid = Times.layout(all);
                if (laid.equals(items)) return;
                var atEnd = view.lastVisible() >= items.size() - 1;
                Sync.to(items, laid, Msg::equals);
                if (atEnd) end.hold();
            });
        });
    }

    private boolean reading;
    /** The chat whose first message is already shown: nothing older here. */
    private String wholeOf;

    /** Scrolling up near the oldest message shown brings the page before it, as F8 does. */
    void nearTop() {
        if (jid == null || reading || jid.equals(wholeOf) || find.away() || items.isEmpty() || view.firstVisible() > 6) return;
        older(t -> { }, true);
    }

    /** The page before the oldest shown, kept in place on screen. */
    void older(java.util.function.Consumer<String> say) { older(say, false); }

    /** {@code stay}: the message at the top of the view keeps its place (a person scrolling); else the view goes to the oldest shown before. */
    private void older(java.util.function.Consumer<String> say, boolean stay) {
        if (jid == null || items.isEmpty()) return;
        var forJid = jid;
        reading = true;
        var oldest = items.get(0).ts();
        var oldestId = items.get(0).id();
        data.io.submit(() -> {
            var page = data.messages(forJid, oldest);
            Platform.runLater(() -> {
                reading = false;
                if (!shows(forJid)) return;
                if (page.isEmpty()) { wholeOf = forJid; say.accept("no older messages in the index"); return; }
                // a call whose states straddle the two pages is on both: kept once
                var shown = new java.util.HashSet<String>();
                for (var m : Albums.flat(items)) shown.add(m.id());
                var all = new ArrayList<Msg>(page.stream().filter(m -> !shown.contains(m.id())).toList());
                all.addAll(Albums.flat(items));
                var top = view.firstVisible();
                var kept = stay && top < items.size() ? items.get(top).id() : oldestId;
                var above = stay ? view.firstOffset() : 0;
                // only what is new goes in, so the rows shown keep their height and are not filled again
                Sync.to(items, Times.layout(all), Msg::equals);
                end.look();
                var at = Math.max(0, Albums.rowOf(items, kept));
                if (stay) view.hang(at, above);
                else view.scrollTo(at);
                say.accept(page.size() + " older messages");
            });
        });
    }

    /** Drawn at once with "sending…"; replaced when the index has the real one. */
    void pending(String text) {
        var now = System.currentTimeMillis() / 1000;
        var last = items.isEmpty() ? null : items.get(items.size() - 1);
        var day = last == null || !Times.date(last.ts()).equals(Times.date(now)) ? Times.day(now) : null;
        items.add(new Msg().fromMe(true).ts(now).text(text).day(day).first(day != null || last == null || !last.fromMe()));
        end.hold();
    }

    /** null hides it. */
    void showContext(String text) {
        context.setText(text == null ? "" : text);
        context.setVisible(text != null);
        context.setManaged(text != null);
    }

}
