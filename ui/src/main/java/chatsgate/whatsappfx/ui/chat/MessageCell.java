package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;

/**
 * A message the way WhatsApp draws it: a flat bubble, ours right in the outgoing tint, theirs left in white (dark: slate); the first
 * of a run from one sender has a tail and, in a group, the sender's name; the time sits inside the bubble at the end of the last line
 * ("Edited" before it); a reply carries its quote; reactions hang off the bottom as a pill; a call is one row; a deleted message
 * says so. A day chip over the first message of a day.
 */
final class MessageCell extends ListCell<Msg> {

    final MessagePane pane;
    // the parts, made with the first message: the list fills its empty space with empty cells, hundreds of them, which show nothing (PRP 002R)
    Label day;
    HBox dayRow;
    Label who, forwarded;
    QuoteBox quote;
    AttachView attach;
    CallBox call;
    AlbumView album;
    MessageBody body;
    /**
     * The room the time needs at the end of the last line: invisible text as wide as the corner's words (measured by the font, so it
     * is right at the first layout), one unbreakable word that moves to a line of its own when the last line is full.
     */
    javafx.scene.text.Text spacer;
    Meta meta;
    StackPane text;
    VBox bubble;
    ReactionPill pill;
    HBox pillRow;
    VBox column;
    SVGPath tailIn, tailOut;
    TextSelect pick;
    HBox line;
    VBox root;
    /** Shown while messages are being ticked to forward (PRP 001A). */
    javafx.scene.control.CheckBox tick;

    MessageCell(MessagePane pane) {
        this.pane = pane;
        setPrefWidth(0);
        setText(null);
    }

    private void build() {
        day = new Label();
        dayRow = new HBox(day);
        who = new Label();
        forwarded = new Label();
        quote = new QuoteBox();
        body = new MessageBody();
        spacer = new javafx.scene.text.Text();
        meta = new Meta();
        text = new StackPane(body);
        pill = new ReactionPill();
        pillRow = new HBox(pill);
        tailIn = Tail.of(false);
        tailOut = Tail.of(true);
        tick = Selection.tick();
        attach = new AttachView(pane);
        album = new AlbumView(pane);
        call = new CallBox(pane.data.hub.config, t -> javafx.application.Platform.runLater(() -> { var w = ChatWindow.current(pane.data.hub); if (w != null) w.status.setText(t); }));
        day.getStyleClass().add("day-chip");
        dayRow.setAlignment(Pos.CENTER);
        dayRow.setPadding(new Insets(10, 0, 8, 0));
        who.getStyleClass().add("msg-who");
        who.setCursor(javafx.scene.Cursor.HAND);
        who.setOnMouseClicked(e -> {
            var m = getItem();
            var w = ChatWindow.of(who);
            if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY || m == null || m.sender() == null || w == null) return;
            e.consume();
            ContactCard.show(w, m.sender(), m.who());
        });
        forwarded.getStyleClass().add("msg-forwarded");
        spacer.setStyle("-fx-font-size: 11px; -fx-fill: transparent;");
        StackPane.setAlignment(body, Pos.TOP_LEFT);
        text.setAlignment(Pos.BOTTOM_RIGHT);
        bubble = new VBox(3, who, forwarded, quote, attach.pic, attach.card, album.node, call, text);
        bubble.setPadding(new Insets(6, 8, 6, 9));
        bubble.maxWidthProperty().bind(pane.view.widthProperty().multiply(0.65));
        // never wider than its share of the list: long words wrap inside it (a minimum of its own width let a long line run off the
        // bubble's edge, PRP 0015)
        bubble.setMinWidth(0);
        pillRow.setPadding(new Insets(0, 10, 0, 10));
        column = new VBox(bubble, pillRow);
        VBox.setMargin(pillRow, new Insets(-6, 0, 0, 0));
        line = new HBox(tailIn, column, tailOut);
        root = new VBox(dayRow, Selection.row(tick, line));
        quote.setOnMouseClicked(e -> jumpToQuoted());
        // right click (or the Menu key) on a bubble: the actions for that message; a call has its files, a deleted message none
        setOnContextMenuRequested(e -> {
            var m = getItem();
            var w = ChatWindow.current(pane.data.hub);
            if (m == null || !m.menu() || w == null) return;
            MessageMenu.of(w, m).show(bubble, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        pick = new TextSelect(body, () -> pane.select.on);
        pick.into(text);
        pane.select.attach(this);
    }

    @Override
    protected void updateItem(Msg m, boolean empty) {
        super.updateItem(m, empty);
        if (root == null) {
            if (empty || m == null) return;
            build();
        }
        pick.clear();
        pick.msg = m;
        if (empty || m == null) {
            setGraphic(null);
            return;
        }
        show(dayRow, m.day() != null);
        day.setText(m.day());
        var showWho = pane.group && !m.fromMe() && m.first() && m.who() != null && !m.who().isBlank() && m.call() == null;
        show(who, showWho);
        who.setText(showWho ? m.who() : "");
        if (showWho) who.setStyle("-fx-text-fill: " + Avatar.COLORS[Math.floorMod(m.who().hashCode(), Avatar.COLORS.length)] + ";");
        show(forwarded, m.forwarded() > 0);
        forwarded.setText(m.forwarded() >= 5 ? "↪ Forwarded many times" : "↪ Forwarded");
        show(quote, m.quoteId() != null);
        if (m.quoteId() != null) quote.set(m);
        var many = !m.album().isEmpty();
        show(album.node, many);
        if (many) album.set(m);
        var drawn = attach.set(many ? new Msg() : m) || many;
        show(call, m.call() != null);
        if (m.call() != null) call.set(m);
        var words = m.call() == null && m.text() != null && !m.text().isBlank();
        body.setVisible(words);
        body.setManaged(words);
        if (m.deleted()) body.set("⊘  " + m.text(), "-fx-font-size: 14px; -fx-font-style: italic; -fx-fill: -wa-deleted-ink;", false);
        else body.set(m.text(), "-fx-font-size: 14.2px;", true);
        if (words) {
            var corner = (m.edited() ? "Edited " : "") + (m.starred() ? "★ " : "") + (m.id() == null ? "sending…" : Times.clock(Albums.members(m).getLast().ts()));
            spacer.setText("    " + corner.replace(' ', ' ') + " ");
            body.corner(spacer, m.text());
        }
        var over = drawn && !words;
        meta.set(m, over);
        move(meta, over ? many ? album.node : attach.pic : text, over);
        show(text, words || !drawn);
        show(pillRow, !m.deleted() && pill.set(m.reactions(), m.myReaction()));
        bubble.getStyleClass().setAll("bubble", m.fromMe() ? "bubble-out" : "bubble-in");
        if (m.first()) bubble.getStyleClass().add("first");
        if (pane.find.found(m)) bubble.getStyleClass().add("found");
        tailIn.setVisible(!m.fromMe() && m.first());
        tailOut.setVisible(m.fromMe() && m.first());
        line.setAlignment(m.fromMe() ? Pos.TOP_RIGHT : Pos.TOP_LEFT);
        pillRow.setAlignment(m.fromMe() ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        root.setPadding(new Insets(m.first() ? 6 : 1, 52, m.reactions().isEmpty() || m.deleted() ? 1 : 3, 52));
        pane.select.paint(this);
        setGraphic(root);
    }

    /** The time goes over a picture without a caption, else into the text's corner. */
    static void move(Meta meta, Pane to, boolean over) {
        if (meta.getParent() == to) return;
        if (meta.getParent() instanceof Pane from) from.getChildren().remove(meta);
        StackPane.setAlignment(meta, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(meta, over ? new Insets(0, 6, 5, 0) : Insets.EMPTY);
        to.getChildren().add(meta);
    }

    /** A click on a quote scrolls to the quoted message when it is among those loaded. */
    void jumpToQuoted() {
        var m = getItem();
        if (m == null || m.quoteId() == null) return;
        var i = Albums.rowOf(pane.items, m.quoteId());
        if (i >= 0) { pane.end.look(); pane.view.scrollTo(Math.max(0, i - 1)); }
    }

    static void show(javafx.scene.Node n, boolean on) {
        n.setVisible(on);
        n.setManaged(on);
    }
}
