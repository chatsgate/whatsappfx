package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.TraversalDirection;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;

/** The AI pane's controls and where they stand; what they do is {@link AiPane}'s. Tab goes from one to the next, Enter presses a button. */
final class AiView {

    final ToggleButton answer = new ToggleButton("Answer for me"), write = new ToggleButton("Write with me");
    final Label hint = words("ai-hint"), sends = words("ai-hint"), count = new Label(), ask = words("ai-ask"), said = words("ai-said"), setup = words("ai-ask");
    final TextArea prompt = area("What do you want to say?", 3), draft = area("The draft appears here. You can also write in it.", 7);
    final Button close = button("✕", "ai-quiet"), go = button("", "ai-main"), stop = button("Stop", "ai-plain"), less = button("−", "ai-quiet"), more = button("+", "ai-quiet"),
            yes = button("Yes", "ai-main"), no = button("No", "ai-plain"), settings = button("Open Settings", "ai-main"),
            send = button("Send", "ai-main"), put = button("Put in the reply box", "ai-plain"), undo = button("Draft before", "ai-plain");
    final VBox askBox = new VBox(8, ask, new HBox(8, no, yes)), setupBox = new VBox(8, setup, settings), work;
    final Region node;

    AiView() {
        var title = new Label("AI reply");
        title.getStyleClass().add("ai-title");
        var head = new HBox(title, grow(), close);
        head.setAlignment(Pos.CENTER_LEFT);
        close.setAccessibleText("Close the AI pane");
        less.setAccessibleText("Send fewer messages");
        more.setAccessibleText("Send more messages");
        less.setTooltip(Tips.of("Fewer messages (at least 5)"));
        more.setTooltip(Tips.of("More messages (at most 50)"));
        put.setTooltip(Tips.of("The draft goes to the box under the chat; nothing is sent"));
        undo.setTooltip(Tips.of("Back to the draft that the last one replaced"));
        var group = new ToggleGroup();
        group.getToggles().addAll(answer, write);
        group.selectedToggleProperty().addListener((o, was, now) -> { if (now == null) was.setSelected(true); });
        for (var t : new ToggleButton[]{answer, write}) t.getStyleClass().setAll("toggle-button", "ai-mode");
        answer.setSelected(true);
        var what = new Button("What goes out?");
        what.getStyleClass().addAll("quiet", "ai-what");
        what.setOnAction(e -> { sends.setVisible(!sends.isVisible()); sends.setManaged(sends.isVisible()); });
        sends.setVisible(false);
        sends.setManaged(false);
        what.setMinWidth(Region.USE_PREF_SIZE);
        var counting = new HBox(6, new Label("Messages to send:"), less, count, more);
        counting.setAlignment(Pos.CENTER_LEFT);
        count.setMinWidth(24);
        count.setAlignment(Pos.CENTER);
        askBox.getStyleClass().add("ai-box");
        setupBox.getStyleClass().add("ai-box");
        VBox.setVgrow(draft, Priority.ALWAYS);
        var last = new FlowPane(8, 8, send, put, undo);
        work = new VBox(10, new HBox(6, answer, write), hint, prompt, counting, what, sends, new HBox(8, go, stop), askBox, said, draft, last, note());
        VBox.setVgrow(work, Priority.ALWAYS);
        var all = new VBox(10, head, setupBox, work);
        all.getStyleClass().add("ai-inside");
        var scroll = new ScrollPane(all);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFocusTraversable(false);
        scroll.getStyleClass().add("ai-pane");
        scroll.addEventFilter(KeyEvent.KEY_PRESSED, AiView::key);
        node = scroll;
    }

    private static Label note() {
        var l = words("ai-hint");
        l.setText("Nothing is sent to the chat until you press Send.");
        return l;
    }

    /** Enter presses the focused button (JavaFX leaves that to Space on some systems); Tab leaves a text box instead of writing a tab. */
    private static void key(KeyEvent e) {
        if (e.isShortcutDown() || e.isAltDown()) return;
        if (e.getCode() == KeyCode.ENTER && e.getTarget() instanceof ButtonBase b) b.fire();
        else if (e.getCode() == KeyCode.TAB && e.getTarget() instanceof TextArea t) t.requestFocusTraversal(e.isShiftDown() ? TraversalDirection.PREVIOUS : TraversalDirection.NEXT);
        else return;
        e.consume();
    }

    static void show(Node n, boolean on) {
        n.setVisible(on);
        n.setManaged(on);
    }

    private static Region grow() {
        var r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static Label words(String style) {
        var l = new Label();
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.getStyleClass().add(style);
        return l;
    }

    private static TextArea area(String promptText, int rows) {
        var a = new TextArea();
        a.setPromptText(promptText);
        a.setWrapText(true);
        a.setPrefRowCount(rows);
        a.setMinHeight(rows * 21 + 14);
        a.getStyleClass().addAll("compose-box", "ai-text");
        return a;
    }

    private static Button button(String text, String style) {
        var b = new Button(text);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.getStyleClass().setAll("button", style);
        return b;
    }
}
