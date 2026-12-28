package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Accounts;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.Unlocks;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import leasegate.frame.TaskbarTheme;

import module java.base;

/**
 * The command line's own settings. "Wallet open" (F6): for up to four hours every request of every kind, groups included, passes
 * without the green window, still written to access.log and still shown as a card after each send; the tray says it is on. It is
 * turned on only here, in the app's own window, never from the command line. When the unlock walls are switched on
 * ({@link Unlocks#REQUIRED}, off for WhatsappFx) the window also takes an unlock code and the reason for it.
 * Reached from the tray; it will move under Settings when that window exists.
 */
public final class CliAccessWindow {

    static CliAccessWindow open;
    private static ScheduledFuture<?> expiry;
    private static final ScheduledExecutorService TIMER =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("wa-wallet-open").factory());

    final Hub hub;
    final Stage stage = new Stage();
    final Label state = new Label(), said = new Label(), featureName = new Label();
    /** Wallet open on or off: the key F6 alone left no way while keys were hidden. */
    final Button wallet = new Button();
    final TextArea reason = new TextArea();
    final TextField code = new TextField();
    Unlocks.Feature feature = Unlocks.Feature.AUTOMATION;

    public static void show(Hub hub) {
        if (open == null) open = new CliAccessWindow(hub);
        open.refresh();
        open.stage.show();
        open.stage.toFront();
        if (Unlocks.REQUIRED) open.reason.requestFocus();
    }

    private CliAccessWindow(Hub hub) {
        this.hub = hub;
        stage.setTitle("Command-line access");
        stage.getIcons().setAll(App.BRAND.icons().window(TaskbarTheme.isDark()));
        var title = styled("Command-line access", "content-title");
        var intro = styled("Programs that use whatsappcli, such as an AI assistant, each need your approval (the green window). "
                + "Wallet open skips that window for up to four hours, for every kind of request, groups included. "
                + "Everything is still written to access.log and every message sent is shown as a notice.", "row-sub");
        intro.setWrapText(true);
        state.getStyleClass().add("row-title");
        state.setWrapText(true);
        said.getStyleClass().add("row-title");
        said.setWrapText(true);
        wallet.getStyleClass().add("primary");
        wallet.setFocusTraversable(false);
        wallet.setOnAction(e -> walletOpen());
        var form = new VBox(14, title, intro, state, wallet);
        if (Unlocks.REQUIRED) {
            reason.setPromptText("Why you need command-line sending");
            reason.setWrapText(true);
            reason.setPrefRowCount(4);
            reason.getStyleClass().add("search-box");
            code.setPromptText("Code from the developer");
            code.getStyleClass().add("search-box");
            code.setOnAction(e -> unlock());
            featureName.getStyleClass().add("row-title");
            form.getChildren().addAll(featureName, reason, code, said);
        }
        form.getStyleClass().add("settings-content");
        form.setMaxWidth(760);
        form.setMaxHeight(Region.USE_PREF_SIZE);
        var center = new StackPane(form);
        center.setPadding(new Insets(24, 40, 0, 40));
        var keys = new KeyRow().bindElsewhere(KeyCode.F6, "Wallet open, 4 hours / off", this::walletOpen);
        if (Unlocks.REQUIRED) keys.bind(KeyCode.F2, "Switch: sending / groups", this::switchFeature).bind(KeyCode.F4, "Unlock", this::unlock);
        keys.bind(KeyCode.ESCAPE, "Close", stage::hide);
        var legend = new HBox(keys.bar);
        legend.setPadding(new Insets(12, 40, 16, 40));
        var root = new VBox(center, legend);
        root.getStyleClass().add("settings-root");
        VBox.setVgrow(center, Priority.ALWAYS);
        var framed = Look.bar(stage, root, false);
        var scene = new Scene(framed, 900, Unlocks.REQUIRED ? 680 : 460);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("chat/chat.css", "settings.css"));
        keys.on(scene, stage);
        stage.setScene(scene);
        Look.dress(hub, stage, framed, () -> "Command-line access", true);
        Keys.watch(stage, this::refresh);
        stage.setOnHidden(e -> { open = null; App.trimWhenHidden(); });
    }

    static Label styled(String text, String style) {
        var l = new Label(text);
        l.getStyleClass().add(style);
        return l;
    }

    void switchFeature() {
        feature = feature == Unlocks.Feature.AUTOMATION ? Unlocks.Feature.GROUPS : Unlocks.Feature.AUTOMATION;
        said.setText("");
        refresh();
    }

    void unlock() {
        var err = hub.unlocks.add(feature, hub.ownUser(), reason.getText(), code.getText());
        said.setText(err == null ? "Unlocked." : err);
        if (err == null) { code.clear(); refresh(); }
    }

    void walletOpen() {
        hub.walletOpen(hub.walletOpen() ? 0 : 4);
        refresh();
    }

    /** The tray says it is on, and says it is off again when the time is up. */
    static void shown(Accounts accounts) {
        if (expiry != null) expiry.cancel(false);
        if (accounts.walletOpen()) {
            Tray.tooltip(Tray.TIP + " - COMMAND LINE OPEN until " + until(accounts.walletOpenUntilMillis()));
            expiry = TIMER.schedule(() -> Platform.runLater(() -> {
                Log.info("wallet open mode ended: its time is up");
                Tray.tooltip(Tray.TIP);
                if (open != null) open.refresh();
            }), accounts.walletOpenUntilMillis() - System.currentTimeMillis() + 1000, TimeUnit.MILLISECONDS);
        } else {
            Tray.tooltip(Tray.TIP);
        }
        if (open != null) open.refresh();
    }

    static String until(long millis) {
        return java.time.LocalTime.ofInstant(java.time.Instant.ofEpochMilli(millis), java.time.ZoneId.systemDefault()).withNano(0).toString();
    }

    void refresh() {
        var words = hub.walletOpen() ? "Close the wallet now" : "Open for 4 hours";
        wallet.setText(Keys.label(words, "F6"));
        wallet.setTooltip(Tips.of(Keys.tip(words, "F6")));
        state.setText(hub.walletOpen() ? "WALLET OPEN until " + until(hub.walletOpenUntilMillis()) + ": every request passes without a window."
                : "Wallet open is off: each program asks you.");
        if (Unlocks.REQUIRED) {
            var number = hub.ownUser();
            featureName.setText((feature == Unlocks.Feature.AUTOMATION ? "Sending from the command line" : "Sending to groups") + "  ·  number " + (number == null ? "not linked" : "+" + number)
                    + "  ·  " + (hub.unlocks.has(feature, number) ? "UNLOCKED" : "locked"));
        }
    }
}
