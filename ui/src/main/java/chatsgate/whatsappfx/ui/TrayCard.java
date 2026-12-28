package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import module java.base;

/**
 * The tray menu in the app's theme (PRP 000Z, sketch 4a / 4b). It behaves as leasegate's TrayMenu, which the gates keep as it is:
 * a borderless window at the cursor that closes when it loses the focus; Up and Down choose, F2 runs, Esc closes. The rows are
 * MenuItems: a graphic is drawn before the text (a number's colour dot), and the item marked {@link #THEME} carries the Dark / Light
 * choice, which switches in place without closing the menu.
 */
final class TrayCard {

    static final double PAD = 14;
    static final String THEME = "theme";

    final Image icon;
    final String title;
    final Supplier<String> colour, status;
    final Supplier<List<MenuItem>> items;
    Stage owner, stage;
    StackPane root;
    VBox card;
    Label state;
    final List<Row> rows = new ArrayList<>();
    int selected = -1;
    long closedAt;
    double atX, atY;

    private record Row(MenuItem item, HBox box) {}

    TrayCard(Image icon, String title, Supplier<String> colour, Supplier<String> status, Supplier<List<MenuItem>> items) {
        this.icon = icon;
        this.title = title;
        this.colour = colour;
        this.status = status;
        this.items = items;
    }

    boolean isShowing() { return stage != null && stage.isShowing(); }

    void toggle(double x, double y) {
        if (isShowing()) { close(); return; }
        if (System.currentTimeMillis() - closedAt < 250) return; // the click that took the focus away
        show(x, y);
    }

    void show(double x, double y) {
        atX = x;
        atY = y;
        build();
        root.setStyle(Theme.css(colour.get()));
        state.setText(status == null ? "" : status.get());
        state.setManaged(!state.getText().isBlank());
        rows(items.get());
        root.applyCss();
        root.layout();
        stage.sizeToScene();
        place(x, y, root.prefWidth(-1), root.prefHeight(-1));
        stage.show();
        stage.toFront();
        stage.requestFocus();
    }

    /** Builds the window and shows it once off screen, so the first real open is fast. */
    void prewarm() {
        build();
        root.setStyle(Theme.css(colour.get()));
        rows(items.get());
        stage.setOpacity(0);
        stage.setX(-32000);
        stage.setY(-32000);
        stage.show();
        Platform.runLater(() -> { stage.hide(); stage.setOpacity(1); });
    }

    void close() {
        if (!isShowing()) return;
        closedAt = System.currentTimeMillis();
        stage.hide();
    }

    void build() {
        if (stage != null) return;
        owner = new Stage(StageStyle.UTILITY);
        owner.setOpacity(0);
        owner.setWidth(1);
        owner.setHeight(1);
        owner.setX(-32000);
        owner.setY(-32000);
        owner.setScene(new Scene(new Region()));
        owner.show();
        stage = new Stage(StageStyle.TRANSPARENT);
        stage.initOwner(owner);
        stage.setAlwaysOnTop(true);
        card = new VBox(header());
        card.getStyleClass().add("tray-card");
        card.setEffect(new DropShadow(14, Color.rgb(0, 0, 0, 0.30)));
        card.setMinWidth(310);
        root = new StackPane(card);
        root.getStyleClass().add("tray-root");
        root.setPadding(new Insets(PAD));
        var scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("tray.css"));
        scene.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case ESCAPE -> close();
                case DOWN -> move(1);
                case UP -> move(-1);
                case F2 -> { if (selected >= 0) run(rows.get(selected)); }
                default -> {}
            }
        });
        stage.setScene(scene);
        stage.focusedProperty().addListener((o, was, now) -> { if (was && !now) close(); });
        var leave = new PauseTransition(Duration.seconds(1.2));
        leave.setOnFinished(e -> { if (!stage.isFocused()) close(); });
        root.setOnMouseExited(e -> leave.playFromStart());
        root.setOnMouseEntered(e -> leave.stop());
    }

    VBox header() {
        var view = new ImageView(icon);
        view.setFitWidth(30);
        view.setFitHeight(30);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        var plate = new StackPane(view);
        plate.getStyleClass().add("tray-plate");
        var name = new Label(title);
        name.getStyleClass().add("tray-name");
        state = new Label();
        state.getStyleClass().add("tray-state");
        state.setWrapText(true);
        state.setMaxWidth(360);
        state.visibleProperty().bind(state.managedProperty());
        var row = new HBox(10, plate, new VBox(1, name, state));
        row.setAlignment(Pos.CENTER_LEFT);
        var band = new VBox(row);
        band.getStyleClass().add("tray-band");
        VBox.setMargin(band, new Insets(0, 0, 4, 0));
        return band;
    }

    void rows(List<MenuItem> list) {
        rows.clear();
        selected = -1;
        card.getChildren().setAll(card.getChildren().getFirst());
        for (var m : list) card.getChildren().add(m instanceof SeparatorMenuItem ? line() : row(m));
        var legend = new Label("↑/↓ choose · F2 run · Esc close");
        legend.getStyleClass().addAll("tray-legend", "key-hint");
        Keys.show(legend);
        card.getChildren().add(legend);
    }

    static Region line() {
        var r = new Region();
        r.getStyleClass().add("tray-line");
        VBox.setMargin(r, new Insets(4, 0, 4, 0));
        return r;
    }

    HBox row(MenuItem m) {
        var label = new Label(m.getText());
        label.setMnemonicParsing(false);
        label.getStyleClass().add("tray-text");
        if (m.isDisable()) label.getStyleClass().add("off");
        var box = new HBox(8);
        if (m.getGraphic() != null) box.getChildren().add(m.getGraphic());
        box.getChildren().add(label);
        if (THEME.equals(m.getUserData())) {
            var grow = new Region();
            HBox.setHgrow(grow, Priority.ALWAYS);
            box.getChildren().addAll(grow, ThemeRow.choice(() -> show(atX, atY)));
        }
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("tray-row");
        box.setMaxWidth(Double.MAX_VALUE);
        if (!m.isDisable()) {
            var index = rows.size();
            rows.add(new Row(m, box));
            box.setOnMouseEntered(e -> select(index));
            box.setOnMouseClicked(e -> run(rows.get(index)));
        }
        return box;
    }

    void move(int step) {
        if (rows.isEmpty()) return;
        select(selected < 0 ? (step > 0 ? 0 : rows.size() - 1) : Math.floorMod(selected + step, rows.size()));
    }

    void select(int index) {
        if (selected >= 0 && selected < rows.size()) rows.get(selected).box().getStyleClass().remove("sel");
        selected = index;
        rows.get(index).box().getStyleClass().add("sel");
    }

    /** The theme row switches in place and stays open; any other row closes the menu, then runs. */
    void run(Row r) {
        if (THEME.equals(r.item().getUserData())) {
            var at = selected;
            Theme.toggle();
            show(atX, atY);
            if (at >= 0 && at < rows.size()) select(at);
            return;
        }
        close();
        Platform.runLater(r.item()::fire);
    }

    /** Bottom right corner at the cursor (the taskbar is usually below), kept inside the screen. */
    void place(double x, double y, double w, double h) {
        var screens = Screen.getScreensForRectangle(x, y, 1, 1);
        var b = (screens.isEmpty() ? Screen.getPrimary() : screens.getFirst()).getVisualBounds();
        var top = y - h + PAD;
        if (top < b.getMinY()) top = y - PAD;
        stage.setX(Math.max(b.getMinX(), Math.min(x - w + PAD, b.getMaxX() - w)));
        stage.setY(Math.max(b.getMinY(), Math.min(top, b.getMaxY() - h)));
    }
}
