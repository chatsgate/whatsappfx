package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.theme.Scale;
import chatsgate.whatsappfx.ui.theme.Theme;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import module java.base;

/**
 * The app's one dialog (PRP 002W), in place of the toolkit's Alert, TextInputDialog and ChoiceDialog: the app's own bar, the theme
 * and the colour of the number it is asked over, a heading, what it means, something to type or to choose from if there is, and
 * the buttons at the right, the one that goes on last. Enter takes the button that has the focus, or goes on from a box or a
 * list; Esc leaves things as they are; Left and Right move between the buttons. After {@link #safe} the focus starts on the
 * button that changes nothing, so Enter at once is harmless. A function key meant for the window underneath does nothing here.
 * FX thread.
 */
public final class Ask {

    /** For pictures and tests: called with each dialog once it shows. */
    static volatile Consumer<Stage> shown;

    final Stage stage = new Stage();
    final Window owner;
    final VBox body = new VBox();
    final Button yes = new Button("OK"), no = new Button("Cancel");
    private Node focus;
    private boolean safe, one, went;

    private Ask(Window owner, String title) {
        this.owner = owner;
        stage.setTitle(title);
        body.getStyleClass().addAll("win-body", "ask-body");
        body.setPrefWidth(460);
        yes.getStyleClass().add("primary");
    }

    /** A dialog over {@code owner} (null: over nothing, for the tray), with {@code title} in its bar. */
    public static Ask over(Window owner, String title) { return new Ask(owner, title); }

    public Ask head(String words) { return add(label(words, "ask-head")); }

    public Ask text(String words) { return add(label(words, "ask-text")); }

    /** Somebody's words, or the thing the question is about, set off on a tint. */
    public Ask quote(String words) {
        var l = label(words, "ask-quote");
        l.setMaxWidth(Double.MAX_VALUE);
        return add(l);
    }

    public Ask add(Node n) {
        body.getChildren().add(n);
        return this;
    }

    public Ask width(double w) {
        body.setPrefWidth(w);
        return this;
    }

    /** The word on the button that goes on. */
    public Ask yes(String words) {
        yes.setText(words);
        return this;
    }

    /** As {@link #yes}, for what cannot be taken back: the button wears the danger colour. */
    public Ask danger(String words) {
        yes.getStyleClass().setAll("button", "danger");
        return yes(words);
    }

    public Ask no(String words) {
        no.setText(words);
        return this;
    }

    /** The focus starts on the button that changes nothing. */
    public Ask safe() {
        safe = true;
        return this;
    }

    /** True when the person went on. */
    public boolean confirmed() {
        build();
        stage.showAndWait();
        return went;
    }

    /** One line to type, {@code initial} in it and selected; a secret is shown as dots. Empty when the person left. */
    public Optional<String> typed(String initial, int columns, boolean secret) {
        var box = secret ? new PasswordField() : new TextField(initial == null ? "" : initial);
        box.setPrefColumnCount(columns);
        focus = box;
        add(box);
        var ok = confirmed();
        var typed = box.getText();
        box.clear();
        return ok ? Optional.of(typed) : Optional.empty();
    }

    /** One of {@code all} to choose with Up and Down, {@code current} chosen at first. Empty when the person left. */
    public <T> Optional<T> chosen(T current, Collection<T> all) {
        var list = new ListView<T>();
        list.getItems().setAll(all);
        list.getSelectionModel().select(current);
        list.setFixedCellSize(34);
        list.setPrefHeight(Math.min(all.size(), 9) * 34 + 10);
        list.getStyleClass().add("ask-list");
        list.setOnMouseClicked(e -> { if (e.getClickCount() == 2) yes.fire(); });
        stage.setOnShown(e -> list.scrollTo(Math.max(0, list.getSelectionModel().getSelectedIndex() - 3)));
        focus = list;
        add(list);
        return confirmed() ? Optional.ofNullable(list.getSelectionModel().getSelectedItem()) : Optional.empty();
    }

    /** Something to read, with one button; it does not wait. */
    public void show() {
        one = true;
        build();
        stage.show();
    }

    private void build() {
        var hub = Look.hub(owner);
        if (owner != null) stage.initOwner(owner);
        stage.initModality(one ? Modality.NONE : owner != null ? Modality.WINDOW_MODAL : Modality.APPLICATION_MODAL);
        stage.setResizable(false);
        no.setVisible(!one);
        no.setManaged(!one);
        for (var b : new Button[]{no, yes}) b.setMinWidth(Region.USE_PREF_SIZE);
        cap(yes, safe ? null : "Enter");
        cap(no, "Esc");
        yes.setOnAction(e -> { went = true; stage.close(); });
        no.setOnAction(e -> stage.close());
        var buttons = new HBox(no, yes);
        buttons.getStyleClass().add("ask-buttons");
        add(buttons);
        var root = Look.bar(stage, body, true);
        root.setStyle(Theme.css(Look.colour(owner)));
        var scene = new Scene(root, Color.web(Theme.role(Look.colour(owner), "chat")));
        scene.getStylesheets().setAll(Scale.sheets());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        stage.setScene(scene);
        if (hub != null) stage.getIcons().setAll(Look.icons(hub));
        Popups.closeWith(stage);
        var first = safe && !one ? no : focus != null ? focus : yes;
        var after = stage.getOnShown();
        stage.setOnShown(e -> {
            first.requestFocus();
            if (first instanceof TextInputControl t) t.selectAll();
            if (after != null) after.handle(e);
            var s = shown;
            if (s != null) s.accept(stage);
        });
    }

    private void key(KeyEvent e) {
        var c = e.getCode();
        var at = stage.getScene().getFocusOwner();
        if (c == KeyCode.ESCAPE) (one ? yes : no).fire();
        else if (c == KeyCode.ENTER) (at instanceof Button b ? b : yes).fire();
        else if ((c == KeyCode.LEFT || c == KeyCode.RIGHT) && at instanceof Button && !one) (c == KeyCode.LEFT ? no : yes).requestFocus();
        else if (!c.isFunctionKey()) return;
        e.consume();
    }

    private static void cap(Button b, String key) {
        if (key == null) return;
        b.setTooltip(Tips.of(Keys.tip(b.getText(), key)));
        b.setGraphic(Keys.cap(key));
        b.setContentDisplay(ContentDisplay.RIGHT);
    }

    private static Label label(String words, String style) {
        var l = new Label(words);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.getStyleClass().add(style);
        return l;
    }
}
