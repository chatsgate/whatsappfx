package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Look;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.ui.open.OpenMenu;
import chatsgate.whatsappfx.ui.open.Opener;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import module java.base;

/**
 * The photos of the open chat, and the videos of its albums, inside the app (PRP 001S): the one clicked at once (its small picture until the file is here), the
 * arrows through the others. O opens it in its program, W chooses that program, F shows it in its folder, R replies to it, M is its menu, Esc closes.
 */
final class PhotoViewer {

    /** The one open, so a second click reuses it. */
    static PhotoViewer open;

    final ChatWindow w;
    final Stage stage = new Stage();
    final ImageView view = new ImageView();
    final Label note = new Label(), where = new Label(), caption = new Label();
    final StackPane stand = new StackPane(view, note);
    final Button withButton = button("Open with…", "W", this::openWith);
    List<Msg> photos = List.of();
    int at;
    /** One photo is decoded at a time: a held arrow key passed over many, all decoded at once, and filled the memory (PRP 002R). */
    private static final Object ONE = new Object();
    /** Counts the photos turned to; what was begun for an earlier one stops. */
    private volatile int turn;
    private long turned;
    private double wide, high;
    private final PauseTransition resized = new PauseTransition(Duration.millis(300));
    /** The file of the photo shown; null while it is on its way. */
    Path file;

    private PhotoViewer(ChatWindow w) {
        this.w = w;
        view.setPreserveRatio(true);
        view.setSmooth(true);
        view.fitWidthProperty().bind(stand.widthProperty());
        view.fitHeightProperty().bind(stand.heightProperty());
        stand.setMinSize(0, 0);
        VBox.setVgrow(stand, Priority.ALWAYS);
        note.getStyleClass().add("photo-note");
        StackPane.setAlignment(note, Pos.BOTTOM_CENTER);
        where.getStyleClass().add("photo-where");
        var row = new FlowPane(8, 8, icon("left", "Previous", "Left", () -> go(-1)), where, icon("right", "Next", "Right", () -> go(1)),
                icon("open", "Open in its app", "O", this::external), withButton, icon("folder", "Show in folder", "F", this::reveal),
                icon("reply", "Reply", "R", this::reply), icon("more", "More: the message's menu", "M", this::more));
        row.setAlignment(Pos.CENTER);
        row.getStyleClass().add("photo-row");
        caption.setWrapText(true);
        caption.getStyleClass().add("photo-caption");
        var root = new VBox(stand, caption, row);
        root.getStyleClass().add("photo-root");
        var framed = Look.bar(stage, root, false);
        var scene = new Scene(framed, 900, 712);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("chat/chat.css"));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        stage.setScene(scene);
        stage.initOwner(w.stage);
        Look.dress(w.hub, stage, framed, stage::getTitle, true, () -> framed.setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(w.hub.colour(), true)));
        resized.setOnFinished(e -> larger());
        stand.widthProperty().addListener(o -> resized.playFromStart());
        stand.heightProperty().addListener(o -> resized.playFromStart());
        stage.setOnHidden(e -> {
            if (open == this) open = null;
            turn++;
            resized.stop();
            view.setImage(null);
        });
    }

    static void show(ChatWindow w, Msg clicked) {
        if (open != null && open.w != w) open.stage.close();
        if (open == null) open = new PhotoViewer(w);
        open.photos = photos(w.pane.items, clicked);
        open.at = Math.max(0, indexOf(open.photos, clicked.id()));
        open.draw();
        open.stage.show();
        open.stage.toFront();
    }

    /** Every photo and sticker, and every album's video, among the loaded messages, oldest first. */
    static List<Msg> photos(List<Msg> items, Msg clicked) {
        var all = new ArrayList<Msg>();
        for (var row : items)
            for (var m : Albums.members(row))
                if (m.pic() != null && (m.pic().still() || !row.album().isEmpty() || Objects.equals(m.id(), clicked.id()))) all.add(m);
        return indexOf(all, clicked.id()) < 0 ? List.of(clicked) : all;
    }

    static int indexOf(List<Msg> list, String id) {
        for (var i = 0; i < list.size(); i++) if (Objects.equals(list.get(i).id(), id)) return i;
        return -1;
    }

    void key(KeyEvent e) {
        if (e.isControlDown() || e.isAltDown() || e.isMetaDown() || e.isShiftDown()) return;
        switch (e.getCode()) {
            case LEFT, UP -> go(-1);
            case RIGHT, DOWN -> go(1);
            case O -> external();
            case W -> openWith();
            case F -> reveal();
            case R -> reply();
            case M -> more();
            case ESCAPE -> stage.close();
            default -> { return; }
        }
        e.consume();
    }

    void go(int by) {
        var to = Math.clamp(at + by, 0, photos.size() - 1);
        if (to == at) return;
        at = to;
        draw();
    }

    void draw() {
        var m = photos.get(at);
        var p = m.pic();
        file = null;
        turn++; // a photo still on its way is not to appear over a video
        where.setText((at + 1) + " of " + photos.size());
        stage.setTitle((m.fromMe() ? "You" : m.who() == null ? "Photo" : m.who()) + "  ·  " + Times.day(m.ts()) + " " + Times.clock(m.ts()));
        view.setImage(p.thumb64() == null ? null : new Image(new ByteArrayInputStream(Base64.getDecoder().decode(p.thumb64()))));
        caption.setText(m.plain() == null ? "" : m.plain());
        caption.setVisible(!caption.getText().isBlank());
        caption.setManaged(caption.isVisible());
        if (!p.still()) { say("Video: O plays it"); return; }
        say(p.file() == null ? "Downloading…" : "");
        load();
    }

    /** The window grew: the photo once more, sharp at the new size. */
    private void larger() {
        if (file != null && (width() > wide * 1.15 || height() > high * 1.15)) load();
    }

    private double width() { return Math.min(2400, Math.max(stand.getWidth(), 860) * scale()); }

    private double height() { return Math.min(2400, Math.max(stand.getHeight(), 560) * scale()); }

    private double scale() { return Math.clamp(stage.getOutputScaleX(), 1, 3); }

    /** The photo as large as it is drawn. Turning fast, only the one stopped at is fetched and decoded. */
    private void load() {
        var m = photos.get(at);
        var p = m.pic();
        var mine = ++turn;
        var now = System.nanoTime();
        var fast = now - turned < 300_000_000L;
        turned = now;
        wide = width();
        high = height();
        int pw = (int) Math.ceil(wide), ph = (int) Math.ceil(high);
        Thread.ofVirtual().name("photo-view").start(() -> {
            try {
                if (fast) Thread.sleep(120);
                if (mine != turn) return;
                var f = w.pane.show.source.fetch(p);
                Image img;
                synchronized (ONE) {
                    if (mine != turn) return;
                    img = Thumbs.decode(f, pw, ph);
                }
                Platform.runLater(() -> {
                    if (mine != turn) return;
                    file = f;
                    if (img != null) view.setImage(img);
                    larger(); // it may have grown while the photo was on its way
                    say(img != null ? "" : "This picture cannot be drawn here: O opens it in its app");
                });
            } catch (Exception e) {
                Log.warn("photo not shown: " + e.getMessage());
                Platform.runLater(() -> { if (mine == turn) say(e instanceof PicGone ? "No longer on WhatsApp" : "Could not be downloaded: " + e.getMessage()); });
            }
        });
    }

    void say(String text) {
        note.setText(text);
        note.setVisible(!text.isEmpty());
    }

    void external() {
        var p = photos.get(at).pic();
        if (!p.still()) Attachments.with(w.pane, p, f -> Opener.open(w.pane.data.hub.config, f, Attachments.say(w.pane)));
        else if (file != null) Opener.open(w.pane.data.hub.config, file, t -> Platform.runLater(() -> say(t)));
    }

    void openWith() {
        if (file == null) return;
        var menu = new ContextMenu();
        menu.setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(w.hub.colour()));
        menu.getItems().addAll(OpenMenu.items(w.pane.data.hub.config, stage, file, t -> Platform.runLater(() -> say(t)), false));
        menu.show(withButton, Side.TOP, 0, 0);
    }

    void reveal() {
        if (file != null) Opener.reveal(file, t -> Platform.runLater(() -> say(t)));
    }

    void reply() {
        var m = photos.get(at);
        stage.close();
        w.startReply(m);
    }

    /** The whole message menu of this one (forward, react, star, delete), over the chat. */
    void more() {
        var m = photos.get(at);
        stage.close();
        var at = w.pane.view.localToScreen(w.pane.view.getWidth() / 2, w.pane.view.getHeight() / 3);
        if (m.actionable() && at != null) MessageMenu.of(w, m).show(w.pane.view, at.getX(), at.getY());
    }

    /** A button that is its icon; the word and the key are in its tooltip. */
    private static Button icon(String name, String word, String key, Runnable action) {
        var b = new Button(null, Icons.of(name, 20, "ink-text"));
        b.getStyleClass().add("quiet");
        b.setTooltip(Tips.of(Keys.tip(word, key)));
        b.setFocusTraversable(false);
        b.setOnAction(e -> action.run());
        return b;
    }

    private static Button button(String text, String key, Runnable action) {
        var b = new Button(Keys.label(text, key));
        b.setTooltip(Tips.of(Keys.tip(text.length() > 1 ? text : "Left".equals(key) ? "Previous" : "Next", key)));
        b.setMnemonicParsing(false);
        if (text.length() == 1) b.getStyleClass().add("glyph");
        b.setFocusTraversable(false);
        b.setOnAction(e -> action.run());
        return b;
    }
}
