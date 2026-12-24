package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.ai.*;
import chatsgate.whatsappfx.ui.SettingsWindow;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.AiView.show;

/**
 * The pane at the right of a chat where an AI drafts an answer with the person's own key (PRP 002K): "Answer for me" from the last
 * messages alone, "Write with me" from what the person wants to say, and a further wish changes the draft.
 *
 * <p>NOTHING IS EVER SENT TO A CHAT WITHOUT A PERSON PRESSING SEND ON THE TEXT THEY SEE. There is no automatic mode and no timer, and
 * none may be added: {@link #send} is reached only from the Send button. A draft is asked for only by a press too, and the first
 * time per provider the person is asked whether the messages may go there.
 *
 * <p>What is in the pane belongs to the open chat ({@link AiDrafts}); changing the chat, closing the pane or the window ends a
 * running request. FX thread; the reading of the chat and the request are not.
 */
final class AiPane {

    final ChatWindow w;
    final MessagePane chat;
    final Config config;
    final AiView v = new AiView();
    final AiDock dock;
    /** Counts the requests: an answer to one that was ended or replaced is dropped. */
    private int asked;
    private boolean running;
    private AiCall call;
    private String before;
    /** Whom the question on screen is about; the provider may be changed in Settings while it stands there. */
    private String askedAbout;

    AiPane(ChatWindow w) {
        this.w = w;
        this.chat = w.pane;
        this.config = w.hub.config;
        dock = new AiDock(chat.node, v.node);
        v.node.setVisible(false);
        v.close.setOnAction(e -> close());
        v.write.selectedProperty().addListener((o, was, now) -> refresh());
        v.go.setOnAction(e -> go());
        v.stop.setOnAction(e -> stop("Stopped."));
        v.less.setOnAction(e -> count(-5));
        v.more.setOnAction(e -> count(5));
        v.yes.setOnAction(e -> { config.aiAgreed(askedAbout, true); show(v.askBox, false); go(); });
        v.no.setOnAction(e -> { show(v.askBox, false); v.said.setText("Nothing was sent to " + AiTarget.of(config).label() + "."); v.go.requestFocus(); });
        v.settings.setOnAction(e -> SettingsWindow.showAi(w.hub));
        v.send.setOnAction(e -> send());
        v.put.setOnAction(e -> put());
        v.undo.setOnAction(e -> { var now = v.draft.getText(); v.draft.setText(before); before = now; refresh(); });
        v.prompt.addEventFilter(KeyEvent.KEY_PRESSED, e -> { if (e.getCode() == KeyCode.ENTER && !e.isShiftDown()) { go(); e.consume(); } });
        v.draft.textProperty().addListener((o, was, now) -> buttons());
        // the write box under the pane cannot be seen: whoever goes there gets the chat back
        chat.compose.node().focusWithinProperty().addListener((o, was, now) -> uncover());
        dock.covers.addListener((o, was, now) -> uncover());
        w.stage.focusedProperty().addListener((o, was, now) -> { if (now && open()) refresh(); }); // back from Settings
        show(v.askBox, false);
        enter();
    }

    boolean open() { return v.node.isVisible(); }

    boolean focused() { return open() && v.node.isFocusWithin(); }

    void toggle() {
        if (open()) close();
        else if (chat.jid == null) w.status.setText("Open a chat first.");
        else {
            var atEnd = Flows.lastVisible(chat.view) >= chat.items.size() - 1;
            v.node.setVisible(true);
            refresh();
            // the chat is narrower now and its messages taller: the last one stays in view
            if (atEnd && !chat.items.isEmpty()) Platform.runLater(() -> chat.view.scrollTo(chat.items.size() - 1));
            (v.setupBox.isVisible() ? v.settings : v.write.isSelected() ? v.prompt : v.go).requestFocus();
        }
    }

    void close() {
        if (!open()) return;
        stop("Stopped: the pane was closed.");
        show(v.askBox, false);
        v.node.setVisible(false);
        chat.compose.focus();
    }

    /** Esc in the pane: ends a running request, else closes the pane. False when the keys are elsewhere. */
    boolean escape() {
        if (!focused()) return false;
        if (running) stop("Stopped.");
        else close();
        return true;
    }

    private void uncover() {
        if (dock.covers.get() && chat.compose.focused()) Platform.runLater(() -> { if (dock.covers.get() && chat.compose.focused()) close(); });
    }

    /** The open chat is left, or the window closes: what is here stays with it. */
    void leave() {
        stop("Stopped: another chat was opened.");
        show(v.askBox, false);
        AiDrafts.keep(w.hub.account, chat.jid, new AiDrafts.Kept(v.write.isSelected(), v.prompt.getText(), v.draft.getText(), before, v.said.getText()));
    }

    /** A chat was opened: what was here for it before. */
    void enter() {
        var k = AiDrafts.take(w.hub.account, chat.jids);
        (k.write() ? v.write : v.answer).setSelected(true);
        v.prompt.setText(k.prompt());
        v.draft.setText(k.draft());
        before = k.before();
        v.said.setText(k.said());
        refresh();
    }

    private void count(int by) {
        config.aiMessages(config.aiMessages() + by);
        show(v.askBox, false);
        refresh();
    }

    /** Everything that depends on the settings, the mode and whether a request runs. */
    void refresh() {
        var t = AiTarget.of(config);
        var unsafe = AiKeys.unsafe();
        var missing = unsafe != null ? unsafe : !AiKeys.has(t.provider()) ? "AI replies are off until you enter a key of your own (" + t.provider().label + " is chosen now). It is entered in Settings, AI replies." : t.problem();
        show(v.setupBox, missing != null);
        show(v.settings, unsafe == null);
        show(v.work, missing == null);
        v.setup.setText(missing == null ? "" : missing);
        var write = v.write.isSelected();
        show(v.prompt, write);
        v.hint.setText(write ? "Say what you want to answer; the draft follows it. Then say what to change, as often as you like." : "A whole answer to the latest messages, for you to read and change.");
        v.count.setText(String.valueOf(config.aiMessages()));
        v.sends.setText("The last " + config.aiMessages() + " text messages of this chat go to " + t.label() + " when you ask for a draft. People are called " + (chat.group ? "Me, Person 1, Person 2" : "Me and Them") + "; no photos, files or phone numbers go along.");
        buttons();
    }

    private void buttons() {
        var none = v.draft.getText().isBlank();
        v.go.setText(running ? "Writing…" : !v.write.isSelected() ? (none ? "Write the answer" : "Write it again") : none ? "Write the draft" : "Change the draft");
        v.go.setDisable(running);
        show(v.stop, running);
        v.draft.setEditable(!running);
        v.send.setDisable(running || none);
        v.put.setDisable(running || none);
        show(v.undo, before != null && !running);
        show(v.said, !v.said.getText().isEmpty());
    }

    private void say(String text) {
        v.said.setText(text);
        buttons();
    }

    /** A draft is asked for, by a press. */
    void go() {
        if (running || chat.jid == null) return;
        refresh();
        if (v.setupBox.isVisible()) return;
        var t = AiTarget.of(config);
        var wish = v.write.isSelected() ? v.prompt.getText().strip() : "";
        if (v.write.isSelected() && wish.isEmpty()) { say("Write first what you want to say."); v.prompt.requestFocus(); return; }
        if (!config.aiAgreed(t.agreement())) {
            v.ask.setText("The last " + config.aiMessages() + " messages of this chat go to " + t.label() + ". Is that all right? You are asked once for " + t.label() + "; it then holds for every chat in which you ask for a draft.");
            askedAbout = t.agreement();
            show(v.askBox, true);
            v.no.requestFocus(); // a second Enter must not say yes
            return;
        }
        var mine = ++asked;
        var from = chat.jid;
        var group = chat.group;
        var n = config.aiMessages();
        var now = v.draft.getText();
        var pressed = v.go.isFocused();
        running = true;
        say("");
        if (pressed) v.stop.requestFocus();
        w.data.io.submit(() -> {
            List<AiLine> lines;
            try {
                lines = AiLines.of(w.data.messages(from, null), group, n);
            } catch (RuntimeException e) {
                Platform.runLater(() -> done(mine, null, "The messages of this chat could not be read.", 0));
                return;
            }
            Platform.runLater(() -> {
                if (mine != asked || !running) return;
                if (lines.isEmpty() && wish.isEmpty()) { done(mine, null, "There are no text messages in this chat to answer.", 0); return; }
                call = AiCall.start(t, AiPrompt.system(config.aiInstruction()), AiPrompt.user(lines, wish, now), (text, problem) -> Platform.runLater(() -> done(mine, text, problem, lines.size())));
            });
        });
    }

    private void done(int mine, String text, String problem, int sent) {
        if (mine != asked || !running) return;
        running = false;
        call = null;
        var here = v.stop.isFocused();
        if (text != null) {
            before = v.draft.getText().isBlank() ? null : v.draft.getText();
            v.draft.setText(text);
            v.prompt.clear();
        }
        say(problem != null ? problem : "Written from " + sent + (sent == 1 ? " message" : " messages") + ". Read it, change what you like, then press Send.");
        if (here) (problem != null ? v.go : v.draft).requestFocus();
    }

    private void stop(String why) {
        if (!running) return;
        asked++;
        running = false;
        if (call != null) call.stop();
        call = null;
        var here = v.stop.isFocused();
        say(why);
        if (here) v.go.requestFocus();
    }

    /** What the reply box is busy with and an answer from here would get in the way of, or null. */
    private String busy() {
        return w.hub.archive() ? "This is an imported archive: nothing can be sent from it." : w.voice.active() ? "A voice message is being recorded. Send or delete it first."
                : w.editing != null ? "You are editing a message in the reply box. Finish that first." : null;
    }

    /** The Send button, and only that: the text in the box goes to the open chat the way the reply box sends. */
    private void send() {
        var text = v.draft.getText().strip();
        var jid = chat.jid;
        if (running || jid == null || text.isEmpty()) return;
        var why = busy();
        if (why != null) { say(why); return; }
        clear();
        w.sendText(jid, text, () -> back(jid, text));
    }

    /** It did not go: the text is in the pane of its chat again. */
    private void back(String jid, String text) {
        if (ChatWindow.current(w.hub) != w || !chat.shows(jid)) { AiDrafts.back(w.hub.account, jid, text); return; }
        var since = v.draft.getText();
        v.draft.setText(since.isBlank() ? text : text + "\n" + since);
        say("Not sent: the text is here again.");
    }

    private void put() {
        var text = v.draft.getText().strip();
        if (running || text.isEmpty()) return;
        var why = busy();
        if (why != null) { say(why); return; }
        if (chat.compose.outgoing().isEmpty()) chat.compose.set(text);
        else chat.compose.insert("\n" + text);
        clear();
        if (dock.covers.get()) close();
        else chat.compose.focus();
    }

    private void clear() {
        before = null;
        v.draft.clear();
        say("");
    }
}
