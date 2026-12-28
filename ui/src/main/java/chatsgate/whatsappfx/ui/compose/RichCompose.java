package chatsgate.whatsappfx.ui.compose;

import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import chatsgate.whatsappfx.ui.KeyHelp;
import prosefx.view.embed.MarkdownEditor;
import prosefx.writer.Writer;

import module java.base;

/**
 * prosefx's Markdown editor in the write pill, the writer's dictation in the row under it (F3 in the box, the same shared speechfx
 * microphone, service and keys as Voice Typing and fxterm), sending {@link WaText}. Drafts and messages to edit come in through
 * {@link WaDraft}. The editor's own find (Ctrl+F, Ctrl+H) is kept out: in a one-message box its bar would only be in the way.
 */
public final class RichCompose implements Compose {

    final MarkdownEditor md = new MarkdownEditor();
    final Writer writer = new Writer(md);
    final StackPane box;
    final FlowPane tools;
    final ComposeFit fit;
    final Label prompt = new Label("Type a message");
    final ReadOnlyBooleanWrapper empty = new ReadOnlyBooleanWrapper(true);
    final ObservableBooleanValue dictating;

    RichCompose(Map<String, String> roles, boolean dark) {
        var view = md.view();
        fit = new ComposeFit(view);
        tools = ComposeTools.of(md, writer);
        ComposeTools.guard(tools, this::dictate);
        dictating = ComposeTools.dictating(tools);
        prompt.getStyleClass().add("compose-prompt");
        prompt.setMouseTransparent(true);
        prompt.visibleProperty().bind(empty.getReadOnlyProperty().and(view.focusedProperty().not()));
        StackPane.setAlignment(prompt, Pos.CENTER_LEFT);
        box = new StackPane(view, prompt);
        box.getStyleClass().add("rich-compose");
        box.setMinWidth(0);
        // as narrow as the pill leaves it: the text wraps there (the editor's own minimum ran it past the pill in a narrow window, PRP 0015)
        view.setMinWidth(0);
        StackPane.setAlignment(view, Pos.TOP_LEFT);
        view.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.isShortcutDown() && (e.getCode() == KeyCode.F || e.getCode() == KeyCode.H)) e.consume();
            // Tab indents a list item; anywhere else it moves on, as from any other box (the editor would swallow it)
            if (e.getCode() == KeyCode.TAB && !e.isShortcutDown() && !e.isAltDown() && WaKeys.tabLeaves(view.model())) {
                e.consume();
                view.requestFocusTraversal(e.isShiftDown() ? javafx.scene.TraversalDirection.PREVIOUS : javafx.scene.TraversalDirection.NEXT);
            }
        });
        // WhatsApp's own closing *, ~ and ``` make the mark as they are typed (the editor's ** and ~~ stay)
        view.addEventFilter(KeyEvent.KEY_TYPED, e -> {
            if (e.isControlDown() && !e.isAltDown() || e.isMetaDown()) return;
            if (WaKeys.typed(view.model(), e.getCharacter())) e.consume();
        });
        md.onChange(this::changed);
        restyle(roles, dark);
    }

    void changed() {
        empty.set(md.view().model().state().getDoc().getTextContent().isBlank());
        fit.again();
    }

    @Override public Node node() { return box; }

    @Override public Node tools() { return tools; }

    @Override public boolean focused() { return md.view().isFocused(); }

    @Override public void focus() { md.focus(); }

    @Override public String draft() { return md.getMarkdown(); }

    @Override public void restore(String draft) {
        md.setMarkdown(draft);
        // not on an empty text: offset 0 there puts the caret before the paragraph, and the first key typed starts a second one (workaround for prosefx PRP 0014)
        if (!draft.isEmpty()) md.setCaretSourceOffset(draft.length());
        changed();
    }

    @Override public String outgoing() { return WaText.of(md.getMarkdown(), WaKeys.tight(md.view().model().state().getDoc())); }

    @Override public void set(String whatsappText) { restore(WaDraft.markdown(whatsappText)); }

    @Override public void clear() { restore(""); }

    @Override public void insert(String text) { md.view().model().type(text); }

    @Override public ObservableBooleanValue empty() { return empty.getReadOnlyProperty(); }

    /** Shift+Enter as in WhatsApp: the next item in a list, the next marker on a line typed as an item or quote, else a line break. */
    @Override public boolean newline() {
        WaKeys.shiftEnter(md.view().model());
        return true;
    }

    @Override public boolean dictates() { return true; }

    @Override public void dictate() { KeyHelp.dictate(box.getScene().getWindow(), writer::dictate); }

    @Override public boolean busy() { return writer.busy(); }

    @Override public ObservableBooleanValue dictating() { return dictating; }

    @Override public boolean stop() { return writer.stop(); }

    @Override public void nextIssue() { writer.nextIssue(); }

    @Override public void restyle(Map<String, String> roles, boolean dark) { md.view().setTheme(ComposeTheme.of(roles, dark)); }

    @Override public void close() { writer.close(); }
}
