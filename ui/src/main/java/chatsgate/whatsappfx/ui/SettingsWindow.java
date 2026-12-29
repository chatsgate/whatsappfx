package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Activity;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Autostart;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.ui.link.LinkWindow;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import leasegate.frame.TaskbarTheme;
import leasegate.ui.AccessListWindow;

import module java.base;

/**
 * Settings, shaped like WhatsApp's own: a list of sections on the left, one section at a time on the right, each row a title with
 * a grey line under it and, where there is something to switch, a switch at the end. Linking a device is not here: that is the
 * Link window, which opens by itself when the PC is not linked. Up and Down choose the section, the F-keys on the legend do the
 * section's actions, Esc closes. Made when opened and dropped when closed.
 */
public final class SettingsWindow {

    /** One settings window per number. */
    private static final Map<Hub, SettingsWindow> OPEN = new ConcurrentHashMap<>();

    final Hub hub;

    /** One action of a section: a key, its legend label and what it does. */
    record Act(KeyCode key, String label, Runnable run) {}

    enum Section {
        LINKED("Linked device", "This " + chatsgate.whatsappfx.wire.Os.DEVICE + "'s link to your phone"),
        NUMBER("This number", "Its name and colour; add another number"),
        PROGRAMS("Command line", "Programs approved to use whatsappcli"),
        ATTACHMENTS("Attachments", "What was filed, and where"),
        GOOGLE("Google contacts", "Names from your address book"),
        CALLS("Calls and transcription", "Calls on this " + chatsgate.whatsappfx.wire.Os.DEVICE + ", transcription, keys"),
        SOUND("Sound", "Microphone, speaker, ringing, quiet test"),
        AI("AI replies", "Drafts with a key of your own"),
        NOTIFICATIONS("Notifications", "Cards, balloons, sounds, calls"),
        GENERAL("General", "Theme, start at logon, add a number"),
        ABOUT("About", "Version, updates, data, licences");

        final String title, sub;

        Section(String title, String sub) {
            this.title = title;
            this.sub = sub;
        }
    }

    static final String RUN = "run", MORE = "more";
    /** The actions no row or switch does: with keys hidden these stay at the bottom as words to click. */
    static final Set<String> NO_ROW = Set.of("Revoke all", "Copy state", "Remove key", "Add account", "Remove selected", "Next account", "Sync now");
    /** The rows' tooltips of the section as drawn now: while one is up, the section is not redrawn under it. */
    private final List<Tooltip> tips = new ArrayList<>();
    final Stage stage = new Stage();
    final VBox side = new VBox();
    final VBox content = new VBox();
    final StackPane legend = new StackPane();
    final Label said = new Label();
    Section current = Section.LINKED;
    List<Act> acts = List.of();
    String status = "";
    long removeAsked;
    /** A mouse button is down: the two-second redraw waits, or it replaces the node under the pointer and the click is lost. */
    boolean pressed;
    int googleSel;

    static boolean isOpen() {
        return !OPEN.isEmpty();
    }

    /** This number's open settings window, or null. */
    static SettingsWindow window(Hub hub) {
        return OPEN.get(hub);
    }

    /** FX thread. Opens this number's settings window, or brings it forward. */
    public static void show(Hub hub) {
        var w = OPEN.computeIfAbsent(hub, SettingsWindow::new);
        w.stage.show();
        w.stage.setIconified(false);
        w.stage.toFront();
        w.stage.requestFocus();
    }

    /** As {@link #show}, on the section where the number's name and colour are set. */
    public static void showNumber(Hub hub) {
        show(hub);
        OPEN.get(hub).choose(Section.NUMBER);
    }

    /** As {@link #show}, on the section where a key for AI replies is entered. */
    public static void showAi(Hub hub) {
        show(hub);
        OPEN.get(hub).choose(Section.AI);
    }

    /** The one line that says how things stand, on top of the tray menu and in the chats window. */
    static String headline(Hub hub) {
        var s = hub.status();
        if (hub.archive()) return "An imported archive: history read from a backup, not linked to WhatsApp";
        if (!Boolean.TRUE.equals(s.get("connectorAlive"))) return "The WhatsApp connector is not running";
        if (!Boolean.TRUE.equals(s.get("loggedIn"))) return "Not linked to WhatsApp: open settings to link this " + chatsgate.whatsappfx.wire.Os.DEVICE;
        var who = s.get("pushName") == null ? "" : " as " + s.get("pushName");
        var online = s.get("connectedSince") != null;
        return "Linked" + who + (online ? ", online" : ", offline")
                + (num(s, "approvals") == 0 ? "" : " · " + num(s, "approvals") + " program approval" + (num(s, "approvals") == 1 ? "" : "s"));
    }

    private SettingsWindow(Hub hub) {
        this.hub = hub;
        var title = new Label("Settings");
        title.getStyleClass().add("settings-title");
        side.getStyleClass().add("settings-side");
        var sideBox = new VBox(title, side);
        sideBox.getStyleClass().add("settings-sidebox");
        sideBox.setMinWidth(300);
        sideBox.setMaxWidth(300);
        content.getStyleClass().add("settings-content");
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("settings-scroll");
        said.getStyleClass().add("settings-said");
        said.setWrapText(true);
        var foot = new VBox(6, said, legend);
        foot.getStyleClass().add("settings-foot");
        var right = new BorderPane(scroll);
        right.setBottom(foot);
        var root = new BorderPane(right);
        root.setLeft(sideBox);
        root.getStyleClass().add("settings-root");
        var framed = Look.bar(stage, root, false);
        var scene = new Scene(framed, 980, 700);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("chat/chat.css", "settings.css"));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        scene.addEventFilter(KeyEvent.ANY, e -> Activity.touch());
        scene.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> pressed = true);
        scene.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> pressed = false);
        stage.focusedProperty().addListener((o, was, now) -> pressed = false);
        stage.setScene(scene);
        Look.dress(hub, stage, framed, () -> "Settings - " + hub.title(), true);
        Keys.watch(stage, this::refresh);
        stage.setOnHidden(e -> { OPEN.remove(hub, this); App.trimWhenHidden(); });
        buildSide();
        new Refresher(stage, () -> { if (!pressed && tips.stream().noneMatch(Tooltip::isShowing)) refresh(); });
    }

    void key(KeyEvent e) {
        var c = e.getCode();
        if (c == KeyCode.ESCAPE) { stage.hide(); e.consume(); return; }
        if (c == KeyCode.DOWN || c == KeyCode.UP) {
            var all = Section.values();
            var i = Math.max(0, Math.min(all.length - 1, current.ordinal() + (c == KeyCode.DOWN ? 1 : -1)));
            choose(all[i]);
            e.consume();
            return;
        }
        for (var a : acts) if (a.key() == c) { a.run().run(); e.consume(); return; }
    }

    void choose(Section s) {
        current = s;
        said.setText("");
        buildSide();
        refresh();
    }

    void buildSide() {
        side.getChildren().clear();
        for (var s : Section.values()) {
            var t = new Label(s.title);
            t.getStyleClass().add("side-title");
            var d = new Label(s.sub);
            d.getStyleClass().add("side-sub");
            var item = new VBox(2, t, d);
            item.getStyleClass().add("side-item");
            if (s == current) item.getStyleClass().add("selected");
            item.setOnMouseClicked(e -> choose(s));
            side.getChildren().add(item);
        }
    }

    /** Rebuilds the right-hand side from the app's state; every two seconds while the window shows. */
    void refresh() {
        var s = hub.status();
        status = StatusText.of(s);
        var rows = new ArrayList<Node>();
        var list = new ArrayList<Act>();
        rows.add(header(current.title));
        switch (current) {
            case LINKED -> linked(s, rows, list);
            case NUMBER -> NumberSection.build(this, rows, list);
            case PROGRAMS -> programs(s, rows, list);
            case ATTACHMENTS -> attachments(s, rows, list);
            case GOOGLE -> google(rows, list);
            case CALLS -> CallsSection.build(this, rows, list);
            case SOUND -> SoundSection.build(this, rows, list);
            case AI -> AiSection.build(this, rows, list);
            case NOTIFICATIONS -> NotificationsSection.build(this, rows, list);
            case GENERAL -> general(s, rows, list);
            case ABOUT -> about(rows, list);
        }
        acts = List.copyOf(list);
        tips.clear();
        for (var r : rows) tip(r);
        content.getChildren().setAll(rows);
        var keys = new KeyRow();
        for (var a : acts) keys.add(a.key().getName(), a.label(), a.run(), !NO_ROW.contains(a.label()));
        keys.add("Esc", "Close", stage::hide, true);
        legend.getChildren().setAll(keys.bar);
    }

    /** A row's tooltip: its long explanation if it has one, else what it does; with the key that does the same. */
    private void tip(Node row) {
        var more = (String) row.getProperties().get(MORE);
        var act = acts.stream().filter(a -> row.getProperties().get(RUN) == a.run()).findFirst().orElse(null);
        if (more == null && act == null) return;
        var words = more != null ? more : act.label();
        var tip = Tips.of(act == null ? words : Keys.tip(words, act.key().getName()));
        Tooltip.install(row, tip);
        tips.add(tip);
    }

    void linked(Map<String, Object> s, List<Node> rows, List<Act> acts) {
        if (hub.archive()) {
            var of = hub.ownUser() == null ? "" : ", of +" + hub.ownUser();
            rows.add(row("An imported archive", "History from a phone's backup" + of + ". Nothing is sent from it.",
                    "History read from a phone's backup with 'whatsappcli import-backup'" + of + ". It is never linked: read and search it here and with whatsappcli; nothing is sent from it.", null, false));
            return;
        }
        var linked = Boolean.TRUE.equals(s.get("loggedIn"));
        rows.add(row(linked ? String.valueOf(s.get("pushName")) : "Not linked",
                linked ? "+" + digits(s.get("jid")) : s.get("logoutReason") == null ? "Link this " + chatsgate.whatsappfx.wire.Os.DEVICE + " to your WhatsApp to get your chats here" : "WhatsApp ended the link: " + s.get("logoutReason"), null, !linked));
        rows.add(row("Connection", s.get("connectedSince") == null ? "offline" : "online for " + StatusText.ago((Long) s.get("connectedSince")), null, s.get("connectedSince") == null));
        var quiet = s.get("secondsSinceLastEvent") instanceof Long l ? l : null;
        rows.add(row("Last heard", quiet == null ? "never" : StatusText.human(quiet) + " ago" + StatusText.warning(quiet), null, quiet != null && quiet > 5 * 86400));
        var restarts = num(s, "restarts");
        var alive = Boolean.TRUE.equals(s.get("connectorAlive"));
        rows.add(row("Connector", alive ? "running" + (restarts > 0 ? ", restarted " + restarts + " times" : "") : "DOWN", null, !alive));
        if (s.get("banReason") != null) rows.add(row("Banned", String.valueOf(s.get("banReason")), null, true));
        if (!linked) acts.add(new Act(KeyCode.F4, "Link this " + chatsgate.whatsappfx.wire.Os.DEVICE, () -> LinkWindow.show(hub)));
        else acts.add(new Act(KeyCode.F10, "Unlink this " + chatsgate.whatsappfx.wire.Os.DEVICE, this::forget));
        rows.add(clickable(row(linked ? "Unlink this " + chatsgate.whatsappfx.wire.Os.DEVICE : "Link this " + chatsgate.whatsappfx.wire.Os.DEVICE, linked ? "Ends the link; only the phone can link this " + chatsgate.whatsappfx.wire.Os.DEVICE + " again" : "Open the link window: a QR code, or a phone number", null, linked),
                linked ? this::forget : () -> LinkWindow.show(hub)));
    }

    void programs(Map<String, Object> s, List<Node> rows, List<Act> acts) {
        var n = num(s, "approvals");
        rows.add(clickable(row("Approved now", n == 0 ? "None" : n + " program" + (n == 1 ? "" : "s"), n == 0 ? "A program using whatsappcli is asked about, and you approve it with F2 in a green window"
                : "An approval ends when that program closes or at its time", null, false),
                () -> new AccessListWindow<>(hub.callers.engine, App.NO_PASSPHRASE, App.BRAND).show()));
        rows.add(clickable(row("Command-line access", hub.walletOpen() ? "WALLET OPEN: no window asks until " + java.time.LocalTime.ofInstant(java.time.Instant.ofEpochMilli(hub.walletOpenUntilMillis()), java.time.ZoneId.systemDefault()).withNano(0)
                : "Each program asks you", hub.walletOpen() ? "Every request passes with no window until then." : "Wallet open skips the window for up to four hours.", null, hub.walletOpen()), () -> CliAccessWindow.show(hub)));
        rows.add(row("Access log", chatsgate.whatsappfx.wire.Paths2.home().resolve("run").resolve("access.log").toString(), null, false));
        var reports = hub.config.bugReports();
        rows.add(clickable(row("Anonymous bug reports: " + (reports ? "on" : "off"), reports ? "Once a day, counts of what went wrong: no names, numbers or messages. The last one sent is in run/last-report.json" : "Nothing is sent", null, false),
                () -> { hub.config.bugReports(!reports); refresh(); }));
        acts.add(new Act(KeyCode.F5, "Approved programs", () -> new AccessListWindow<>(hub.callers.engine, App.NO_PASSPHRASE, App.BRAND).show()));
        acts.add(new Act(KeyCode.F6, "Revoke all", () -> { hub.callers.revokeAll(); say("Every program approval revoked: the next use of whatsappcli asks again."); refresh(); }));
        acts.add(new Act(KeyCode.F2, "Wallet open…", () -> CliAccessWindow.show(hub)));
    }

    void attachments(Map<String, Object> s, List<Node> rows, List<Act> acts) {
        rows.add(row("Filed", num(s, "mediaFiled") + "  (queued " + num(s, "mediaQueued") + ")", null, false));
        rows.add(row("Not fetched", num(s, "mediaNotFetched") + "  (off per chat until whatsappcli policy turns them on)", null, false));
        rows.add(row("Lost", num(s, "mediaExpired") + " expired, " + num(s, "mediaFailed") + " failed, " + num(s, "mediaTooLarge") + " too large", null, false));
        rows.add(clickable(row("Folder", hub.config.mediaRoot() + (hub.config.mediaFolder().isBlank() ? "  (default)" : ""), null, false), this::chooseMediaFolder));
        acts.add(new Act(KeyCode.F9, "Change folder", this::chooseMediaFolder));
    }

    /** Names from Google address books (PRP 000S): the person's own credentials.json, any number of accounts, a cached copy matched by phone number. */
    void google(List<Node> rows, List<Act> acts) {
        var g = chatsgate.whatsappfx.core.google.GoogleContacts.shared();
        var list = g.accounts();
        if (googleSel >= list.size()) googleSel = 0;
        rows.add(clickable(row("Credentials", g.hasCredentials() ? "credentials.json chosen (client " + g.clientId() + ")" : "Not chosen: {press F2|click} to choose your credentials.json",
                "Create a Desktop-app OAuth client in your own Google Cloud project, download its credentials.json and choose it here. The README's \"Contact names from Google\" says how.", null, !g.hasCredentials()), this::chooseCredentials));
        if (list.isEmpty()) rows.add(clickable(row("Accounts", "None yet. {Press F4|Click here} to sign in to a Google account in your browser", null, false), this::addGoogle));
        for (var i = 0; i < list.size(); i++) {
            var a = list.get(i);
            var sync = a.lastSyncAt == 0 ? "never synced" : "synced " + StatusText.human((System.currentTimeMillis() - a.lastSyncAt) / 1000) + " ago";
            var index = i;
            rows.add(clickable(row((i == googleSel ? "> " : "") + (a.email == null ? a.id : a.email),
                    a.contacts + " contacts, " + a.numbers + " numbers; " + sync + "; " + a.lastStatus + (a.includeOther ? "; with other contacts" : ""), null, !"ok".equals(a.lastStatus)), () -> { googleSel = index; refresh(); }));
        }
        rows.add(clickable(row("Matching", "By phone number. Country code: " + (hub.config.googleDefaultCountry().isBlank() ? "not set{ (F9)|}" : "+" + hub.config.googleDefaultCountry()),
                "Numbers written the national way need your country code. Names: Google, then your WhatsApp saved name, then ~their own name, then the number.", null, false), this::askCountry));
        rows.add(clickable(row("Other contacts", "People you only emailed: " + (hub.config.googleOtherContacts() ? "on" : "off") + "{ (F3)|}", "Applies to accounts added from now on.", null, false),
                () -> { hub.config.googleOtherContacts(!hub.config.googleOtherContacts()); refresh(); }));
        acts.add(new Act(KeyCode.F2, "Choose credentials.json", this::chooseCredentials));
        acts.add(new Act(KeyCode.F4, "Add account", this::addGoogle));
        if (!list.isEmpty()) {
            acts.add(new Act(KeyCode.F5, "Remove selected", () -> { g.removeAccount(list.get(googleSel).id); googleSel = 0; say("Account removed and its cache deleted."); refresh(); }));
            acts.add(new Act(KeyCode.F6, "Next account", () -> { googleSel = (googleSel + 1) % list.size(); refresh(); }));
            acts.add(new Act(KeyCode.F7, "Sync now", () -> {
                say("Syncing …");
                Thread.ofVirtual().start(() -> { var r = g.syncAll(); Platform.runLater(() -> { say(r); refresh(); }); });
            }));
        }
        acts.add(new Act(KeyCode.F3, "Other contacts on/off", () -> { hub.config.googleOtherContacts(!hub.config.googleOtherContacts()); refresh(); }));
        acts.add(new Act(KeyCode.F9, "Country code", this::askCountry));
    }

    void chooseCredentials() {
        var chooser = new javafx.stage.FileChooser();
        chooser.setTitle("Your Google OAuth client file (credentials.json)");
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("JSON", "*.json"));
        var f = chooser.showOpenDialog(stage);
        if (f == null) { say("Credentials unchanged."); return; }
        try {
            chatsgate.whatsappfx.core.google.GoogleContacts.shared().setCredentials(f.toPath());
            say("Credentials saved in the app's folder. Now add an account{ (F4)|}.");
        } catch (Exception e) {
            say("Not used: " + e.getMessage());
        }
        refresh();
    }

    void addGoogle() {
        var g = chatsgate.whatsappfx.core.google.GoogleContacts.shared();
        if (!g.hasCredentials()) { say("Choose your credentials.json first{ (F2)|}."); return; }
        say("Your browser opens to sign in to Google; finish there (up to 5 minutes) …");
        Thread.ofVirtual().start(() -> {
            try {
                var a = g.addAccount(hub.config.googleOtherContacts(), chatsgate.whatsappfx.core.google.GoogleOAuth::openBrowser);
                Platform.runLater(() -> { say("Added " + a.email + ": " + a.lastStatus + ", " + a.contacts + " contacts."); refresh(); });
            } catch (Exception e) {
                Log.warn("google sign-in failed: " + e.getMessage());
                Platform.runLater(() -> { say("Sign-in did not finish: " + e.getMessage()); refresh(); });
            }
        });
    }

    void askCountry() {
        Ask.over(stage, "Google contacts").head("Country code").text("Calling code for numbers saved without one, no plus (91, 44, 1 ...). Blank skips them.")
                .yes("Set").typed(hub.config.googleDefaultCountry(), 8, false).ifPresent(v -> {
            hub.config.googleDefaultCountry(v);
            chatsgate.whatsappfx.core.google.GoogleContacts.shared().defaultCountry(v);
            say("Country code set. {Press F7 to sync|Sync} again so numbers are re-read.");
            refresh();
        });
    }

    void general(Map<String, Object> s, List<Node> rows, List<Act> acts) {
        ThemeRow.add(this, rows, acts);
        BottomBarRows.add(this, rows, acts);
        var auto = Boolean.TRUE.equals(s.get("autostart"));
        rows.add(clickable(row("Start at logon", auto ? "On, in the tray" : "Off: a " + chatsgate.whatsappfx.wire.Os.DEVICE + " offline for about 14 days is unlinked by WhatsApp", toggle(auto, this::toggleAutostart), !auto), this::toggleAutostart));
        rows.add(clickable(row("Notifications", "Cards, balloons, sounds and incoming calls", null, false), () -> choose(Section.NOTIFICATIONS)));
        rows.add(clickable(row("Calls and transcription", "Calls, transcription, recording and keys", null, false), () -> choose(Section.CALLS)));
        acts.add(new Act(KeyCode.F7, "Start at logon on/off", this::toggleAutostart));
        rows.add(clickable(row("WhatsApp sounds", "Use the sounds of the WhatsApp Desktop on this " + chatsgate.whatsappfx.wire.Os.DEVICE,
                "The sounds are copied to your own sounds folder, never shipped. A click imports them; 'whatsappcli sounds reset' goes back to the built-in chimes.", null, false), this::importSounds));
        acts.add(new Act(KeyCode.F8, "Import WhatsApp sounds", this::importSounds));
        rows.add(clickable(row("Add a number", "Another phone number in its own window and colour",
                "Up to " + chatsgate.whatsappfx.daemon.Accounts.MAX + " numbers. Its window opens with a QR code to scan from that phone.", null, false), this::addNumber));
        acts.add(new Act(KeyCode.F4, "Add a number", this::addNumber));
        Runnable free = () -> Memory.free(this::say);
        rows.add(clickable(row("Free memory now", "Clears what can be made again",
                "On Windows it also moves the rest out of RAM, then says how much. The app does this itself while no window is open.", null, false), free));
        acts.add(new Act(KeyCode.F9, "Free memory now", free));
    }

    /** Same as {@code whatsappcli sounds import}: pure file work, off the FX thread. */
    void importSounds() {
        Thread.ofVirtual().start(() -> {
            String msg;
            try {
                var cs = chatsgate.whatsappfx.wire.SoundImport.find(chatsgate.whatsappfx.wire.SoundImport.defaultRoots());
                var m = chatsgate.whatsappfx.wire.SoundImport.autoMap(cs);
                if (m.isEmpty()) msg = "No WhatsApp sounds found on this " + chatsgate.whatsappfx.wire.Os.DEVICE + ". Point at a folder with: whatsappcli sounds import --from <folder>";
                else {
                    var sb = new StringBuilder();
                    for (var e : m.entrySet()) sb.append(chatsgate.whatsappfx.wire.SoundImport.install(e.getKey(), e.getValue())).append("; ");
                    msg = sb.toString();
                }
            } catch (Exception e) {
                msg = "Sounds not imported: " + e.getMessage();
            }
            var out = msg;
            javafx.application.Platform.runLater(() -> say(out));
        });
    }

    /** A new number, named and coloured by default; its window opens unlinked with the QR (App opens it when the number is added). */
    void addNumber() {
        try {
            hub.app.allow("add a number");
            var h = hub.accounts.add(null, null);
            say("Added \"" + h.title() + "\": its window is open, scan the QR from that phone.");
        } catch (Exception e) {
            say("Could not add a number: " + e.getMessage());
        }
    }

    void about(List<Node> rows, List<Act> acts) {
        var b = AppVersion.now();
        rows.add(row(UpdateText.aboutTitle(b), UpdateText.aboutSub(b), null, false));
        rows.add(row(UpdateText.cliTitle(b), UpdateText.cliSub(b), null, UpdateText.cliWarn(b)));
        rows.add(clickable(row("Updates", b.release() ? "Checks for a newer release and installs it" : "A development build does not update itself", UpdateText.updatesSub(b), null, false), () -> SelfUpdate.run(this::say)));
        acts.add(new Act(KeyCode.F5, "Check for updates", () -> SelfUpdate.run(this::say)));
        rows.add(row("Data", chatsgate.whatsappfx.wire.Paths2.home().toString(), null, false));
        rows.add(row("Licences", "Apache-2.0; the connector is GPL-3.0", "The connector is GPL-3.0 because it links the Signal protocol library.", null, false));
        acts.add(new Act(KeyCode.F8, "Copy state", this::copy));
    }

    /**
     * Ends the link on purpose, after a question that names this window's number, its colour and its title (see {@link UnlinkConfirm}):
     * only the phone can link this PC again, and that costs a full history sync. When WhatsApp ends the link itself, the connector
     * rebuilds a fresh device without asking.
     */
    void forget() {
        UnlinkConfirm.ask(hub, stage, this::unlink);
    }

    private void unlink() {
        hub.app.allow("unlink this " + chatsgate.whatsappfx.wire.Os.DEVICE);
        say("Unlinking …");
        Thread.ofVirtual().start(() -> {
            try {
                var reply = hub.connector.call("logout", Map.of(), 60);
                Platform.runLater(() -> {
                    if (reply.get("ok").getAsBoolean()) { say("This " + chatsgate.whatsappfx.wire.Os.DEVICE + " is unlinked."); LinkWindow.show(hub); }
                    else say("Unlink refused: " + reply.get("error").getAsString());
                    refresh();
                });
            } catch (Exception e) {
                Log.error("logout failed", e);
                Platform.runLater(() -> say("Unlink failed: " + e.getMessage()));
            }
        });
    }

    void toggleAutostart() {
        try {
            var on = Boolean.TRUE.equals(hub.status().get("autostart"));
            var after = on ? Autostart.disable() : Autostart.enable();
            say(Boolean.TRUE.equals(after.get("enabled")) ? "WhatsappFx now starts at logon, in the tray."
                    : "Start at logon is off. Run it at least every fortnight, or WhatsApp unlinks this " + chatsgate.whatsappfx.wire.Os.DEVICE + ".");
        } catch (Exception e) {
            say("Start at logon unchanged: " + e.getMessage());
        }
        refresh();
    }

    /** Saved to whatsappfx_settings.toml at once; the next attachment filed goes there. Files already filed stay where they are. */
    void chooseMediaFolder() {
        var chooser = new javafx.stage.DirectoryChooser();
        chooser.setTitle("Folder for WhatsApp attachments");
        var now = hub.config.mediaRoot().toFile();
        if (now.isDirectory()) chooser.setInitialDirectory(now);
        else if (now.getParentFile() != null && now.getParentFile().isDirectory()) chooser.setInitialDirectory(now.getParentFile());
        var picked = chooser.showDialog(stage);
        if (picked == null) { say("Attachments folder unchanged."); return; }
        hub.config.mediaFolder(picked.getAbsolutePath());
        say("Attachments now go to " + picked.getAbsolutePath() + ". Files already filed stay where they are.");
        refresh();
    }

    void copy() {
        var c = new ClipboardContent();
        c.putString(status);
        Clipboard.getSystemClipboard().setContent(c);
        say("State copied.");
    }

    void say(String text) {
        said.setText(Keys.text(text));
    }

    static Node header(String text) {
        var l = new Label(text);
        l.getStyleClass().add("content-title");
        return l;
    }

    /** A title with a grey line under it, and something at the end if there is one; {@code warn} paints the line amber. */
    static Node row(String title, String sub, Node trailing, boolean warn) {
        var t = new Label(Keys.text(title));
        t.getStyleClass().add("row-title");
        var d = new Label(Keys.text(sub));
        d.getStyleClass().add(warn ? "row-sub-warn" : "row-sub");
        d.setWrapText(true);
        var text = new VBox(2, t, d);
        HBox.setHgrow(text, Priority.ALWAYS);
        var box = new HBox(12, text);
        box.getStyleClass().add("row");
        box.setAlignment(Pos.CENTER_LEFT);
        if (trailing != null) box.getChildren().add(trailing);
        return box;
    }

    /** A row with one short line under its title and the long explanation in its tooltip. */
    static Node row(String title, String sub, String more, Node trailing, boolean warn) {
        var box = row(title, sub, trailing, warn);
        box.getProperties().put(MORE, Keys.text(more));
        return box;
    }

    /** The whole row does what its key does; a switch or button inside keeps its own click. */
    static Node clickable(Node row, Runnable run) {
        row.getStyleClass().add("row-click");
        row.getProperties().put(RUN, run);
        row.setOnMouseClicked(e -> { if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) run.run(); });
        return row;
    }

    /** WhatsApp's switch: a rounded track, green when on, with a round knob. */
    static Node toggle(boolean on, Runnable flip) {
        var knob = new Circle(9);
        knob.getStyleClass().add("knob");
        var track = new StackPane(knob);
        track.getStyleClass().addAll("switch", on ? "on" : "off");
        track.setAlignment(on ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        track.setPadding(new Insets(0, 3, 0, 3));
        track.setMinSize(46, 24);
        track.setMaxSize(46, 24);
        track.setOnMouseClicked(e -> { e.consume(); flip.run(); });
        return track;
    }

    static String digits(Object jid) {
        return jid == null ? "" : String.valueOf(jid).split("[:@]")[0];
    }

    static long num(Map<String, Object> s, String k) {
        return s.get(k) instanceof Number n ? n.longValue() : 0;
    }
}
