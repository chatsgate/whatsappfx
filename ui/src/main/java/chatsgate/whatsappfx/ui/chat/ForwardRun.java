package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.theme.Scale;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.forward.Forwards;
import chatsgate.whatsappfx.daemon.forward.HubPorts;
import chatsgate.whatsappfx.daemon.forward.Item;
import chatsgate.whatsappfx.daemon.forward.Outcome;
import chatsgate.whatsappfx.daemon.forward.Ports;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import module java.base;

/**
 * The forward under way, in the picker's window: one row per chat, its progress ("sending 2 of 3…"), then how many went and, for
 * each message that did not, why. The chats are served one after another, each message once, in the order they were written;
 * nothing failed is tried again. All gone: the window closes by itself a moment later. Something failed: it stays until Enter or Esc.
 */
final class ForwardRun {

    /** The connector and the downloads of a number; a test passes fakes, so nothing reaches WhatsApp. */
    static Function<Hub, Ports> ports = HubPorts::new;

    final ForwardPicker picker;
    final List<ChatRow> targets;
    final Map<String, Label> states = new HashMap<>();
    final Map<String, VBox> fails = new HashMap<>();
    final Map<String, Integer> sent = new HashMap<>(), failed = new HashMap<>();
    final VBox rows = new VBox(10);
    final ScrollPane node = new ScrollPane(rows);
    volatile boolean done;

    ForwardRun(ForwardPicker picker, List<ChatRow> targets) {
        this.picker = picker;
        this.targets = targets;
        node.setFitToWidth(true);
        node.getStyleClass().add("fwd-run");
        VBox.setVgrow(node, Priority.ALWAYS);
        rows.setPadding(new Insets(4, 2, 4, 2));
        for (var t : targets) rows.getChildren().add(row(t));
    }

    VBox row(ChatRow t) {
        var avatar = new Avatar(36, picker.w.data.pictures).set(t.name, t.jid, t.group);
        var name = new OneLine(20);
        name.set(t.name, Scale.BODY);
        var state = new Label("waiting");
        state.getStyleClass().add("fwd-state");
        states.put(t.jid, state);
        var text = new VBox(1, name, state);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        var head = new HBox(10, avatar, text);
        head.setAlignment(Pos.CENTER_LEFT);
        var why = new VBox(2);
        why.setPadding(new Insets(0, 0, 0, 46));
        fails.put(t.jid, why);
        return new VBox(4, head, why);
    }

    void start() {
        var w = picker.w;
        var items = picker.items;
        picker.say("Forwarding… the window says how each chat went");
        w.status.setText("forwarding " + items.size() + (items.size() == 1 ? " message" : " messages") + "…");
        Thread.ofVirtual().name("wa-forward").start(() -> {
            w.hub.app.allow("forward");
            var p = ports.apply(w.hub);
            for (var t : targets) {
                Platform.runLater(() -> state(t, "sending 1 of " + items.size() + "…"));
                Forwards.to(t.jid, items, p, o -> Platform.runLater(() -> landed(t, o, items)));
            }
            Platform.runLater(this::finish);
        });
    }

    void landed(ChatRow t, Outcome o, List<Item> items) {
        (o.ok() ? sent : failed).merge(t.jid, 1, Integer::sum);
        var n = sent.getOrDefault(t.jid, 0) + failed.getOrDefault(t.jid, 0);
        if (!o.ok()) {
            var line = new Label("✗ " + what(items, o.id()) + ": " + o.error());
            line.getStyleClass().add("fwd-fail");
            line.setWrapText(true);
            fails.get(t.jid).getChildren().add(line);
        }
        state(t, n < items.size() ? "sending " + (n + 1) + " of " + items.size() + "…" : summary(t));
    }

    String summary(ChatRow t) {
        var ok = sent.getOrDefault(t.jid, 0);
        var no = failed.getOrDefault(t.jid, 0);
        return (ok == 0 ? "nothing forwarded" : ok == 1 ? "1 forwarded" : ok + " forwarded") + (no == 0 ? "" : ", " + no + " not");
    }

    static String what(List<Item> items, String id) {
        var it = items.stream().filter(i -> Objects.equals(i.id(), id)).findFirst().orElse(null);
        if (it == null) return "a message";
        var words = it.text() == null ? "" : it.text().strip().replace('\n', ' ');
        if (words.isEmpty()) return it.kind() == null ? "a message" : "the " + it.kind();
        return "“" + (words.length() > 40 ? words.substring(0, 40) + "…" : words) + "”";
    }

    void state(ChatRow t, String text) {
        var l = states.get(t.jid);
        l.setText(text);
        l.getStyleClass().removeAll("fwd-state-ok", "fwd-state-bad");
        if (!text.endsWith("…") && !text.equals("waiting")) l.getStyleClass().add(failed.getOrDefault(t.jid, 0) > 0 ? "fwd-state-bad" : "fwd-state-ok");
    }

    void finish() {
        done = true;
        var w = picker.w;
        var ok = sent.values().stream().mapToInt(Integer::intValue).sum();
        var no = failed.values().stream().mapToInt(Integer::intValue).sum();
        var to = String.join(", ", targets.stream().map(t -> t.name).toList());
        w.status.setText(no == 0 ? "forwarded to " + to : "forward: " + no + " of " + (ok + no) + " NOT sent (the Forward window says why)");
        if (ok > 0) chatsgate.whatsappfx.ui.Sound.play("message-sent");
        if (targets.stream().anyMatch(t -> t.is(w.pane.jid))) later(1500, () -> { if (ChatWindow.current(w.hub) == w) w.pane.newer(); });
        if (no == 0) {
            picker.say("Done. Closing…");
            later(1200, picker.stage::close);
        } else {
            picker.say("Done, with failures: nothing was tried again. Enter or Esc closes");
            picker.button(true);
        }
    }

    static void later(double ms, Runnable r) {
        var p = new PauseTransition(Duration.millis(ms));
        p.setOnFinished(e -> r.run());
        p.play();
    }

    boolean finished() {
        return done;
    }
}
