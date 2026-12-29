package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import chatsgate.whatsappfx.core.Activity;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.call.CallEngines;
import chatsgate.whatsappfx.daemon.call.CallOps;
import chatsgate.whatsappfx.daemon.memory.FreeMemory;
import chatsgate.whatsappfx.ui.Look;
import chatsgate.whatsappfx.ui.call.CallWindow;
import chatsgate.whatsappfx.ui.theme.Theme;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The WhatsApp-like chat window: one title bar over the rail and the chats on the left, the open chat as a card on the right,
 * function keys along the bottom, all in the number's colour (see {@link ChatFrame}).
 * Made on demand and dropped whole when closed (no timeline, no listener left on the hub), so idle trim gets the
 * memory back. Letters belong to the search and compose boxes; every action is a function key.
 */
public final class ChatWindow {

    /** One window per number, open or not. */
    static final java.util.Map<Hub, ChatWindow> OPEN = new java.util.concurrent.ConcurrentHashMap<>();

    final Hub hub;
    final ChatData data;
    final ChatList list;
    final MessagePane pane;
    /** The microphone of the pill: WhatsApp's voice message (PRP 0017). */
    final VoiceMessage voice;
    /** The AI's drafts at the right of the chat, closed until asked for (PRP 002K). */
    final AiPane ai;
    final TextField search = new TextField();
    final Label status = new Label();
    final BottomBar bottom;
    /** The bar, the rail with the numbers (a click jumps to that number's window; hidden with one number), the card and the keys line. */
    final ChatFrame frame;
    javafx.scene.Node numbersChip;
    final Stage stage = new Stage();
    volatile boolean minimised;
    String pendingJid;
    /** A reply or an edit under way from the message menu. */
    Msg replyTo, editing;
    boolean liveDue, openChanged;

    /** The open window of this number, or null. */
    public static ChatWindow current(Hub hub) {
        return OPEN.get(hub);
    }

    /** Closes this number's chats window, if open (the number was removed). FX thread. */
    public static void close(Hub hub) {
        var w = OPEN.get(hub);
        if (w != null) w.stage.close();
    }

    /** After a change in Settings or the menu: the line along the bottom of every open window. FX thread. */
    public static void bottomChanged() {
        for (var w : OPEN.values()) w.bottom.show(w.hub.config.showKeys(), w.hub.config.showMemory());
    }

    /** Whether any number has its chats window open. */
    public static boolean anyOpen() {
        return !OPEN.isEmpty();
    }

    /** Opens the window on {@code jid} (null: as it was), or brings the open one forward there. FX thread. */
    public static void show(Hub hub, String jid) {
        show(hub);
        if (jid != null) OPEN.get(hub).goTo(jid);
    }

    /** A draft from the command line: the chat is opened with this text in its write box, and nothing is sent. FX thread. */
    public static void draft(Hub hub, String jid, String text) {
        show(hub, jid);
        var w = OPEN.get(hub);
        if (w.pane.shows(jid)) w.pane.compose.set(text);
        else { w.offered = text; w.offeredTo = jid; } // the chat opens once the list is read
        w.pane.compose.focus();
    }

    /** Opens this number's window, or brings it forward (un-minimised). FX thread. */
    public static void show(Hub hub) {
        var w = OPEN.get(hub);
        if (w == null) {
            w = new ChatWindow(hub);
            OPEN.put(hub, w);
            w.stage.setMaximized(true); // the user's choice, 2026-10-27: from the tray or anywhere, it fills the screen
        }
        w.stage.show();
        w.stage.setIconified(false);
        w.stage.toFront();
        w.search.requestFocus();
    }

    ChatWindow(Hub hub) {
        this.hub = hub;
        chatsgate.whatsappfx.ui.emoji.EmojiImages.preload(); // the colour emoji are read while the window is made
        stage.initStyle(StageStyle.EXTENDED);
        data = new ChatData(hub);
        list = new ChatList(data);
        pane = new MessagePane(data);
        voice = new VoiceMessage(this);
        ai = new AiPane(this);
        search.setPromptText("Search or start a new chat");
        search.textProperty().addListener((o, was, now) -> list.filter(now));
        list.view.selectedItemProperty().addListener((o, was, now) -> {
            if (now == null) return;
            if (now.is(pane.jid)) { pane.same(now); return; } // a live reload re-selects the same chat: not a read
            if (voice.active()) voice.cancel("Voice message deleted: another chat was opened");
            stash();
            pane.open(now);
            unstash();
            opened(now);
        });
        list.view.setOnContextMenuRequested(e -> {
            var n = e.getPickResult().getIntersectedNode();
            while (n != null && !(n instanceof ChatCell)) n = n.getParent();
            var row = e.isKeyboardTrigger() ? list.selected() : n instanceof ChatCell c ? c.getItem() : null;
            if (e.isKeyboardTrigger()) ChatActions.menuOfSelected(this);
            else if (row != null) ChatActions.menu(this, row, n, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        // the Menu key in the search box is the chosen chat's; a right click there keeps the box's own menu
        search.addEventFilter(javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> { if (e.isKeyboardTrigger()) { ChatActions.menuOfSelected(this); e.consume(); } });
        var keys = new Legend()
                .bind(KeyCode.F1, "Settings", () -> chatsgate.whatsappfx.ui.SettingsWindow.show(hub))
                .bind(KeyCode.F2, "Search", search::requestFocus)
                .bind(KeyCode.F3, pane.compose.dictates() ? "Write, dictate" : "Write", this::write)
                .bind(KeyCode.F4, "Numbers", this::nextNumber)
                .bind(KeyCode.F6, "Attach", this::chooseFiles)
                .bind(KeyCode.F5, "Refresh", this::reload);
        if (!"off".equals(hub.config.callsMode())) keys.bind(KeyCode.F7, "Call", this::placeCall);
        keys
                .bind(KeyCode.F8, "Older", () -> pane.older(status::setText))
                .bind(KeyCode.F9, null, this::openOfficial)
                .bind(KeyCode.F10, null, this::closeOfficial)
                .bind(KeyCode.F11, "Maximize", () -> stage.setMaximized(!stage.isMaximized()))
                .bind(KeyCode.F12, "Emoji", pane::toggleEmoji)
                .bind(KeyCode.ESCAPE, "Back", this::escape);
        var side = ChatColumn.of(search, list, search::requestFocus, this::mainMenu, at -> FilterMenu.show(this, at));
        var settingsIcon = Icons.button("settings", 24, "ink-frame", "Settings (F1)");
        settingsIcon.setOnMouseClicked(e -> chatsgate.whatsappfx.ui.SettingsWindow.show(hub));
        numbersChip = keys.bar.getChildren().stream().filter(n -> n instanceof HBox b && b.getChildren().getFirst() instanceof Label l && "F4".equals(l.getText())).findFirst().orElse(null);
        pane.onSend = this::sendButton;
        pane.onInfo = this::contactInfo;
        pane.onVoice = voice::start;
        pane.onCall = this::placeCall;
        pane.onAttach = this::chooseFiles;
        pane.attach.onCancel = this::cancelAttach;
        pane.show.say = status::setText;
        // files and pictures dropped on the chat go to the card, as pasted ones do
        pane.node.setOnDragOver(e -> { var d = e.getDragboard(); if (pane.jid != null && (d.hasFiles() || d.hasImage())) e.acceptTransferModes(javafx.scene.input.TransferMode.COPY); e.consume(); });
        pane.node.setOnDragDropped(e -> { var got = pane.jid == null ? java.util.List.<java.nio.file.Path>of() : Attach.from(e.getDragboard()); attach(got); e.setDropCompleted(!got.isEmpty()); e.consume(); });
        var more = Icons.button("more", 22, "ink-muted", "Menu");
        more.setOnMouseClicked(e -> chatMenu(more));
        var draft = Icons.button("draft", 22, "ink-muted", "AI reply: a draft with your own key, which you read and send");
        draft.setOnMouseClicked(e -> ai.toggle());
        pane.tools.getChildren().addAll(draft, more);
        status.getStyleClass().add("status-line");
        status.visibleProperty().bind(status.textProperty().isNotEmpty());
        status.managedProperty().bind(status.visibleProperty());
        // One quiet line: the keys on the left, the state on the right. The longer reminder is a tooltip, not a third row.
        Tips.on(keys.bar, ("F9 opens and F10 closes the WhatsApp app. F4 goes to the next number. Up and Down choose a chat. Right in the empty search box: pin it, mark it unread or set its labels; Left there: archived chats and lists. Enter opens it, then sends. Shift+Enter is a new line. PgUp and PgDn scroll. Shift+F8 shows every picture of the open chat. A click on the chat's name shows the contact info."
                + " Shift+F3 records a voice message: Enter sends it, Esc deletes it."
                + (pane.compose.dictates() ? " In the write box F3 dictates (again: pause, resume), Esc stops it, Shift+F7 checks spelling; Ctrl+B, Ctrl+I mark bold and italic." : "")));
        bottom = new BottomBar(keys.bar, status);
        bottom.show(hub.config.showKeys(), hub.config.showMemory());
        frame = new ChatFrame(stage, icon(), title(), side, ai.dock, bottom, settingsIcon);
        frame.thickness(Theme.frameThickness());

        var scene = new Scene(frame.root, 1100, 740);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("chat/chat.css", "chat/forward.css"));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> { if (!keys.handle(e)) keys(e); });
        scene.addEventFilter(javafx.event.Event.ANY, e -> Activity.touch());
        stage.setScene(scene);
        stage.setMinWidth(760);
        stage.setMinHeight(480);
        Look.dress(hub, stage, frame.root, this::title, true, this::redressed);
        Keys.strip(frame.root);
        Keys.watch(stage, () -> { Keys.strip(frame.root); Keys.sweep(frame.root); });
        stage.setOnHidden(e -> release());
        stage.iconifiedProperty().addListener((o, was, now) -> { minimised = now; if (now) mayFree(); });
        hub.onProblem = () -> Platform.runLater(this::showProblem);
        showProblem();
        stage.focusedProperty().addListener((o, was, now) -> {
            if (now && pane.jid != null) { Live.of(hub).read(pane.jid); seen(list.selected()); }
        });
        var area = Screen.getPrimary().getVisualBounds();
        stage.setWidth(Math.min(1100, area.getWidth() * 0.9));
        stage.setHeight(Math.min(740, area.getHeight() * 0.9));
        reload();
    }

    /** The open chat is left: what is written and attached there stays with it. A message being edited is let go, its text is not a draft. */
    void stash() {
        if (pane.compose.busy()) pane.compose.stop();
        if (editing != null) pane.compose.clear();
        cancelContext();
        ai.leave();
        Drafts.keep(hub.account, pane.jid, pane.compose.outgoing().isEmpty() ? null : pane.compose.draft(), pane.attach.files);
        pane.compose.clear();
        pane.attach.clear();
    }

    /** A draft from the command line for a chat not open yet. */
    String offered, offeredTo;

    void unstash() {
        ai.enter();
        var d = Drafts.take(hub.account, pane.jids);
        if (offered != null && pane.shows(offeredTo)) {
            pane.compose.set(offered);
            offered = null;
            return;
        }
        if (d == null) return;
        if (d.text() != null) pane.compose.restore(d.text());
        if (!d.files().isEmpty()) pane.attach.set(d.files());
    }

    /** A send that failed gives the text back to the chat it was for, which may no longer be the open one. */
    void giveBack(String jid, String draft) {
        if (OPEN.get(hub) != this || !pane.shows(jid)) { Drafts.back(hub.account, jid, draft); return; }
        var typed = pane.compose.outgoing();
        pane.compose.restore(draft);
        if (!typed.isEmpty()) pane.compose.insert("\n" + typed);
    }

    /** A chat opened: nothing new in it waits here any more. Chosen by a person, a "mark as unread" is lifted on the phone too. */
    void opened(ChatRow row) {
        if (!row.marked) Live.of(hub).read(row.jid);
        else if (!list.auto) {
            ChatActions.mark(this, row.jid, true);
            row.marked = false;
        }
        seen(row);
    }

    /** The count goes at once; a "marked as unread" on the open chat stays until it is chosen again. */
    void seen(ChatRow row) {
        if (row == null) return;
        row.unread = 0;
        list.view.refresh();
    }

    /** "WhatsappFx", and the number's name after it while there are several: the bar, the taskbar and Alt+Tab say the same. */
    String title() {
        return hub.accounts.count() > 1 ? "WhatsappFx - " + hub.title() : "WhatsappFx";
    }

    Image icon() {
        return chatsgate.whatsappfx.ui.AccountBrand.of(hub).icons().header(28);
    }

    /** Again after a change of name, colour, number of numbers or theme: the bar, the rail, the frame's thickness, the scene behind. */
    void redressed() {
        frame.title(title());
        frame.icon(icon());
        frame.thickness(Theme.frameThickness());
        refreshNumbers();
        stage.getScene().setFill(Color.web(Theme.role(hub.colour(), "wash")));
        pane.paintWall();
        pane.compose.restyle(Theme.roles(hub.colour()), Theme.dark());
    }

    /** F3: to the write box; in it, dictation starts, pauses or resumes (the writer's own key, as in fxterm). */
    void write() {
        if (voice.active()) status.setText("A voice message is being recorded: Enter sends it, Esc deletes it");
        else if (pane.compose.focused() && pane.compose.dictates()) pane.compose.dictate();
        else pane.compose.focus();
    }

    /** The rail's buttons for every number (this one ringed), and the F4 chip, shown only while there are several. FX thread. */
    void refreshNumbers() {
        var all = hub.accounts.all();
        var several = all.size() > 1;
        frame.numbers.getChildren().setAll(all.stream().map(h -> NumberBadge.of(h, h == hub, 34, () -> show(h))).toList());
        frame.numbers.setVisible(several);
        frame.numbers.setManaged(several);
        if (numbersChip != null) { numbersChip.setVisible(several); numbersChip.setManaged(several); }
    }

    /** F4: the next number's window (opened if it is closed), round the list. */
    void nextNumber() {
        var all = hub.accounts.all();
        if (all.size() < 2) { status.setText("Only one number"); return; }
        show(all.get((all.indexOf(hub) + 1) % all.size()));
    }

    /** The menu at the end of the filter chips: what the F-keys do, for someone using the mouse. */
    void mainMenu(javafx.scene.Node at) {
        var m = new ContextMenu();
        m.setStyle(Theme.css(hub.colour()));
        var settings = new MenuItem("Settings");
        settings.setOnAction(e -> chatsgate.whatsappfx.ui.SettingsWindow.show(hub));
        var refresh = new MenuItem("Refresh");
        refresh.setOnAction(e -> reload());
        var official = new MenuItem("Open the WhatsApp app");
        official.setOnAction(e -> openOfficial());
        var close = new MenuItem("Close the WhatsApp app");
        close.setOnAction(e -> closeOfficial());
        var fkeys = new javafx.scene.control.CheckMenuItem("Show the keys");
        fkeys.setSelected(hub.config.showKeys());
        fkeys.setOnAction(e -> { hub.config.showKeys(fkeys.isSelected()); bottomChanged(); Keys.changed(); });
        var memory = new javafx.scene.control.CheckMenuItem("Show memory use at the bottom");
        memory.setSelected(hub.config.showMemory());
        memory.setOnAction(e -> { hub.config.showMemory(memory.isSelected()); bottomChanged(); });
        m.getItems().addAll(settings, refresh, new javafx.scene.control.SeparatorMenuItem(), official, close, new javafx.scene.control.SeparatorMenuItem(), fkeys, memory);
        var b = at.localToScreen(at.getBoundsInLocal());
        m.show(at, b.getMinX(), b.getMaxY());
    }

    /** The menu on the open chat's header. */
    void chatMenu(javafx.scene.Node at) {
        var m = new ContextMenu();
        m.setStyle(Theme.css(hub.colour()));
        var older = new MenuItem("Older messages");
        older.setOnAction(e -> pane.older(status::setText));
        var refresh = new MenuItem("Refresh");
        refresh.setOnAction(e -> reload());
        var official = new MenuItem("Open this chat in the WhatsApp app");
        official.setOnAction(e -> openOfficial());
        var pictures = new MenuItem((pane.show.running() ? "Stop showing pictures" : "Show pictures") + Keys.say(" (" + PicBar.KEY + ")", ""));
        pictures.setOnAction(e -> pane.show.toggle());
        var always = new javafx.scene.control.CheckMenuItem("Always show pictures in this chat");
        always.setSelected(pane.show.always.any(pane.jids));
        always.setOnAction(e -> pane.show.always(always.isSelected()));
        pictures.setDisable(pane.jid == null);
        always.setDisable(pane.jid == null);
        var info = new MenuItem(pane.group ? "Group info" : "Contact info");
        info.setOnAction(e -> contactInfo());
        info.setDisable(pane.jid == null);
        var reply = new MenuItem(ai.open() ? "Close the AI reply" : "AI reply…");
        reply.setOnAction(e -> ai.toggle());
        reply.setDisable(pane.jid == null);
        m.getItems().addAll(info, reply, older, refresh, official, pictures, always);
        var row = list.selected();
        if (row != null && row.is(pane.jid)) m.getItems().addAll(0, ChatActions.items(this, row));
        var b = at.localToScreen(at.getBoundsInLocal());
        m.show(at, b.getMinX() - 190, b.getMaxY());
    }

    /** The chat with a number that has none yet: opened empty, nothing is sent. */
    void startChat(String digits) {
        var jid = digits + "@s.whatsapp.net";
        search.clear();
        list.chip("all");
        if (list.rows.stream().noneMatch(r -> r.is(jid))) list.start(new ChatRow(jid, "+" + digits, digits, false, 0, 0));
        goTo(jid);
    }

    /** The open window that shows this node, or null. */
    static ChatWindow of(javafx.scene.Node node) {
        var window = node.getScene() == null ? null : node.getScene().getWindow();
        return OPEN.values().stream().filter(w -> w.stage == window).findFirst().orElse(null);
    }

    /** Selects that chat (a clicked notice); before the first load is in, it is selected when it arrives. */
    void goTo(String jid) {
        search.clear();
        list.held = jid;
        list.filter("");
        pendingJid = jid;
        if (list.rows.stream().anyMatch(r -> r.is(jid))) { list.select(jid); pendingJid = null; }
        pane.compose.focus();
    }

    void reload() {
        var keepJid = pane.jid;
        data.io.submit(() -> {
            var all = data.chats();
            Platform.runLater(() -> {
                list.show(all);
                if (pendingJid != null) { list.select(pendingJid); pendingJid = null; }
                pane.load(keepJid);
                status.setText(all.size() + " chats");
            });
        });
    }

    /**
     * A message arrived in {@code chat} (FX thread). Gathered for a moment, because a reconnect replays dozens: then
     * the list is re-read once and the open chat gets what is new.
     */
    void live(String chat) {
        if (pane.shows(chat)) openChanged = true;
        list.changed.add(chat);
        if (liveDue) return;
        liveDue = true;
        CompletableFuture.delayedExecutor(700, TimeUnit.MILLISECONDS).execute(() -> Platform.runLater(() -> {
            liveDue = false;
            if (OPEN.get(hub) != this) return;
            if (openChanged) pane.newer();
            openChanged = false;
            if (stage.isFocused() && pane.jid != null) Live.of(hub).read(pane.jid);
            data.io.submit(() -> {
                var all = data.chats();
                Platform.runLater(() -> { if (OPEN.get(hub) == this) list.show(all); });
            });
        }));
    }

    /** The open chat's person: a click on the header, or the chat menu. A group shows its members. */
    void contactInfo() {
        if (pane.jid == null) status.setText("Open a chat first.");
        else if (pane.group) GroupCard.show(this, pane.jid, pane.name);
        else ContactCard.show(this, pane.phone != null ? pane.phone + "@s.whatsapp.net" : pane.jid, null);
    }

    void keys(KeyEvent e) {
        var c = e.getCode();
        if (ai.focused()) return; // the AI pane's own keys: Tab, Enter, typing
        // Ctrl+V (Cmd+V on a Mac) or Shift+Insert with files or a picture on the clipboard: they become an attachment, not text
        if (pane.jid != null && ((c == KeyCode.V && e.isShortcutDown()) || (c == KeyCode.INSERT && e.isShiftDown()))) {
            var got = Attach.from(javafx.scene.input.Clipboard.getSystemClipboard());
            if (!got.isEmpty()) { attach(got); e.consume(); }
            return;
        }
        if (pane.emoji.isFocusWithin()) return; // the emoji panel's own keys: arrows, Enter, PgUp, PgDn
        // Shift+F3 records a voice message (all twelve F-keys are taken); while one is recorded, Enter sends it from wherever the focus is
        if (c == KeyCode.F3 && e.isShiftDown() && !e.isShortcutDown() && !e.isAltDown()) { voice.start(); e.consume(); return; }
        if (c == KeyCode.ENTER && !e.isShiftDown() && voice.active()) { voice.send(); e.consume(); return; }
        if (c == KeyCode.F2 && e.isShiftDown() && !e.isShortcutDown() && !e.isAltDown()) { if (pane.jid != null) pane.find.show(); e.consume(); return; }
        if (pane.select.key(e)) return; // the messages from the keyboard, and ticking them to forward (PRP 001A)
        var inBox = pane.compose.focused();
        // Enter while dictating stops it (its last words are still on their way) instead of sending half a sentence
        if (c == KeyCode.ENTER && inBox && !e.isShiftDown() && pane.compose.busy()) { pane.compose.stop(); status.setText("Dictation stopped. Enter sends."); e.consume(); return; }
        if (c == KeyCode.ENTER && inBox && !e.isShiftDown() && pane.attach.pending()) { sendAttachments(); e.consume(); return; }
        if (c == KeyCode.ENTER && inBox && e.isShiftDown() && !pane.compose.newline()) return; // the editor makes the line break itself
        if (c == KeyCode.ENTER && inBox && !e.isShiftDown()) send();
        else if (c == KeyCode.ENTER && inBox) { }
        else if (c == KeyCode.F7 && inBox && e.isShiftDown()) pane.compose.nextIssue();
        else if (c == KeyCode.F8 && e.isShiftDown() && !e.isControlDown() && !e.isAltDown()) pane.show.toggle();
        else if (c == KeyCode.ENTER && search.isFocused() && list.selected() != null) pane.compose.focus();
        else if ((c == KeyCode.UP || c == KeyCode.DOWN) && search.isFocused()) list.move(c == KeyCode.UP ? -1 : 1);
        else if (c == KeyCode.RIGHT && search.isFocused() && search.getText().isEmpty()) ChatActions.menuOfSelected(this);
        else if (c == KeyCode.LEFT && search.isFocused() && search.getText().isEmpty()) FilterMenu.show(this, frame.root.lookup("#more-filters"));
        else if (c == KeyCode.PAGE_UP || c == KeyCode.PAGE_DOWN) { pane.end.look(); pane.view.page(c == KeyCode.PAGE_UP ? -1 : 1); }
        else return;
        e.consume();
    }

    /** F7 and the phone in the chat's header: a voice call to the open chat. The call window opens from the engine. */
    void placeCall() {
        var jid = pane.jid;
        if (jid == null) { status.setText("Choose a chat to call"); return; }
        if (pane.group) { status.setText("Group calls are not built yet"); return; }
        var engine = CallEngines.of(hub);
        if (!engine.canPlace()) { status.setText(CallOps.why(hub)); return; }
        hub.app.allow("place a call");
        status.setText("Calling…");
        Thread.ofVirtual().start(() -> {
            try {
                var s = engine.place(jid, false);
                var who = CallOps.nameOf(hub, jid);
                Platform.runLater(() -> { status.setText(""); CallWindow.show(hub, who, s); });
            } catch (Exception e) {
                var err = e.getMessage() == null ? e.toString() : e.getMessage();
                Platform.runLater(() -> status.setText("Not called: " + err));
            }
        });
    }

    /** F6 and the paperclip: choose files to send to the open chat. */
    void chooseFiles() {
        if (pane.jid == null) { status.setText("choose a chat first"); return; }
        var chooser = new javafx.stage.FileChooser();
        chooser.setTitle("Send files to this chat");
        var picked = chooser.showOpenMultipleDialog(stage);
        if (picked != null) attach(picked.stream().map(java.io.File::toPath).toList());
    }

    /** The files wait on a card above the write box until Enter sends them or Esc drops them. */
    void attach(java.util.List<java.nio.file.Path> files) {
        if (files.isEmpty()) return;
        if (pane.jid == null) { status.setText("choose a chat first"); return; }
        pane.attach.set(files);
        pane.compose.focus();
        status.setText(files.size() + (files.size() == 1 ? " file" : " files") + " ready: Enter sends, Esc cancels");
    }

    void cancelAttach() {
        pane.attach.clear();
        status.setText("attachment cancelled");
        pane.compose.focus();
    }

    /** Enter with files waiting: the text in the box is the caption of the first; each file goes as its own message. */
    void sendAttachments() {
        var jid = pane.jid;
        var files = java.util.List.copyOf(pane.attach.files);
        var caption = pane.compose.outgoing();
        var draft = pane.compose.draft();
        if (jid == null || files.isEmpty()) return;
        pane.attach.clear();
        pane.compose.clear();
        status.setText("sending " + files.size() + (files.size() == 1 ? " file" : " files") + "…");
        data.io.submit(() -> {
            var failed = new java.util.ArrayList<String>();
            for (var i = 0; i < files.size(); i++) {
                try {
                    data.sendFile(jid, files.get(i), i == 0 && !caption.isEmpty() ? caption : null);
                } catch (Exception ex) {
                    Log.warn("chat window file send failed: " + ex.getMessage());
                    failed.add(files.get(i).getFileName() + ": " + ex.getMessage());
                }
            }
            Platform.runLater(() -> {
                if (failed.isEmpty()) status.setText("sent");
                else {
                    status.setText("NOT sent (" + String.join("; ", failed) + ")");
                    if (!caption.isEmpty()) giveBack(jid, draft);
                }
            });
            CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS)
                    .execute(() -> Platform.runLater(() -> { if (OPEN.get(hub) == this) pane.newer(); }));
        });
    }

    /** The send arrow does what Enter in the box does: sends a voice message being recorded, stops dictation, sends files waiting, else the text. */
    void sendButton() {
        if (voice.active()) voice.send();
        else if (pane.compose.busy()) { pane.compose.stop(); status.setText("Dictation stopped. Enter sends."); }
        else if (pane.attach.pending()) sendAttachments();
        else send();
    }

    /** Enter: what the box holds, as WhatsApp text; if it does not go, the box gets back exactly what it held. */
    void send() {
        var text = pane.compose.outgoing();
        var draft = pane.compose.draft();
        var jid = pane.jid;
        if (text.isEmpty() || jid == null) return;
        if (editing != null) {
            var id = editing.id();
            cancelContext();
            pane.compose.clear();
            write("editing", () -> data.edit(jid, id, text), () -> pane.load(jid));
            return;
        }
        pane.compose.clear();
        sendText(jid, text, () -> giveBack(jid, draft));
    }

    /** The text to the chat, as a reply when one is under way; {@code back} gives it back to where it was written when it did not go. */
    void sendText(String jid, String text, Runnable back) {
        if (replyTo != null) {
            var id = replyTo.id();
            cancelContext();
            pane.pending(text);
            write("replying", () -> { try { data.reply(jid, id, text); } catch (Exception e) { Platform.runLater(back); throw e; } }, null);
            CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS)
                    .execute(() -> Platform.runLater(() -> { if (OPEN.get(hub) == this) pane.newer(); }));
            return;
        }
        pane.pending(text);
        status.setText("sending…");
        data.io.submit(() -> {
            String result;
            try {
                data.send(jid, text);
                result = null;
            } catch (Exception ex) {
                Log.warn("chat window send failed: " + ex.getMessage());
                result = ex.getMessage();
            }
            var err = result;
            Platform.runLater(() -> {
                status.setText(err == null ? "sent" : "NOT sent (" + err + "): the text is back in the box");
                if (err != null) back.run();
            });
            // the connector echoes the sent message into the index a moment later
            CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS)
                    .execute(() -> Platform.runLater(() -> { if (OPEN.get(hub) == this) pane.newer(); }));
        });
    }

    /** A blocking write for the message menu. */
    interface Write {
        void run() throws Exception;
    }

    /**
     * Runs a write on the io thread, saying how it went in the status line. {@code then} runs on the FX thread when it succeeded.
     */
    void write(String what, Write body, Runnable then) {
        status.setText(what + "…");
        data.io.submit(() -> {
            String err = null;
            try {
                body.run();
            } catch (Exception ex) {
                err = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                Log.warn("chat window " + what + " failed: " + err);
            }
            var failed = err;
            Platform.runLater(() -> {
                status.setText(failed == null ? what + ": done" : what + " FAILED: " + failed);
                if (failed == null && then != null) then.run();
            });
        });
    }

    /** The official app, for what this one cannot do yet: on the open chat when it has a phone number. */
    void openOfficial() {
        chatsgate.whatsappfx.ui.OfficialApp.open(pane.phone);
        status.setText(pane.phone == null ? "opening the WhatsApp app…" : "opening this chat in the WhatsApp app…");
    }

    /** Ends the official app and its WebView2 processes, which closing its window leaves running. */
    void closeOfficial() {
        status.setText("closing the WhatsApp app…");
        Thread.ofVirtual().start(() -> {
            var n = chatsgate.whatsappfx.ui.OfficialApp.close();
            Platform.runLater(() -> status.setText(n == 0 ? "the WhatsApp app was not running" : "WhatsApp app closed (" + n + " processes ended)"));
        });
    }

    void startReply(Msg m) {
        editing = null;
        replyTo = m;
        var who = m.fromMe() ? "yourself" : m.who() == null ? "them" : m.who();
        var line = m.plain().replace('\n', ' ');
        pane.showContext("Replying to " + who + ":  " + (line.length() > 90 ? line.substring(0, 90) + "…" : line) + "      Esc cancels");
        pane.compose.focus();
    }

    void startEdit(Msg m) {
        replyTo = null;
        editing = m;
        pane.compose.set(m.plain());
        pane.showContext("Editing your message: Enter saves, Esc cancels");
        pane.compose.focus();
    }

    void cancelContext() {
        replyTo = null;
        editing = null;
        pane.showContext(null);
    }

    void react(Msg m, String emoji) {
        var jid = pane.jid;
        write(emoji.isEmpty() ? "removing the reaction" : "reacting " + emoji, () -> data.react(jid, m.id(), emoji), () -> pane.load(jid));
    }

    void star(Msg m, boolean on) {
        var jid = pane.jid;
        write(on ? "starring" : "unstarring", () -> data.star(jid, m.id(), on), () -> pane.load(jid));
    }

    /** The menu's "Delete for everyone…": asked first (Enter deletes, Esc keeps it), as WhatsApp asks. */
    void confirmDelete(Msg m) {
        if (DeleteAsk.confirmed(stage, m.plain())) deleteForEveryone(m);
    }

    /** One of our own messages, gone for everyone; WhatsApp's refusal (too old, offline) shows in the status line. */
    void deleteForEveryone(Msg m) {
        var jid = pane.jid;
        var id = m.id();
        if (jid == null || id == null) return;
        write("deleting for everyone", () -> data.delete(jid, id), () -> {
            pane.load(jid);
            CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS).execute(() -> Platform.runLater(() -> { if (OPEN.get(hub) == this) pane.newer(); }));
        });
    }

    void escape() {
        if (ai.escape()) return;
        if (voice.active()) { voice.cancel(); return; }
        if (pane.emoji.isOpen()) { pane.toggleEmoji(); return; }
        if (pane.find.open()) { pane.find.close(); return; }
        if (pane.select.escape()) return;
        if (pane.compose.stop()) return; // dictation, or the suggestions after it, first (as in fxterm)
        if (pane.attach.pending()) { cancelAttach(); return; }
        if (pane.context.isVisible()) { if (editing != null) pane.compose.clear(); cancelContext(); pane.compose.focus(); }
        else if (pane.compose.focused()) search.requestFocus();
        else if (!search.getText().isEmpty()) search.clear();
        else stage.close();
    }

    void showProblem() {
        frame.trouble.setText(hub.problem() == null ? "" : hub.problem());
    }

    /** Any thread: no chats window is in sight, so what working in them left behind can go. */
    static void mayFree() {
        FreeMemory.afterWindows(() -> OPEN.values().stream().allMatch(w -> w.minimised));
    }

    void release() { // closed: drop everything so the memory can be trimmed
        hub.onProblem = null;
        voice.release();
        stash();
        bottom.close();
        pane.compose.close();
        pane.show.close();
        data.close();
        stage.setScene(null);
        OPEN.remove(hub, this);
        if (OPEN.isEmpty()) chatsgate.whatsappfx.ui.emoji.EmojiImages.release();
        mayFree();
        chatsgate.whatsappfx.ui.App.trimWhenHidden();
        Log.info("chat window closed and released");
    }
}
