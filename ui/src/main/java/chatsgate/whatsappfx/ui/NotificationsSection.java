package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;

import module java.base;

import static chatsgate.whatsappfx.ui.SettingsWindow.row;
import static chatsgate.whatsappfx.ui.SettingsWindow.toggle;

/**
 * Settings, Notifications. Every choice is a click or one F-key.
 */
final class NotificationsSection {

    static final String[][] PARTS = {
            {"cards", "Message cards", "The card with a reply box when a message arrives"},
            {"balloons", "Tray balloons", "The balloon from the tray (menu bar) icon, such as a number that is not linked"},
            {"sounds", "Sounds", "The chime for a new message and the other short sounds"}};
    static final KeyCode[] ALL_KEYS = {KeyCode.F3, KeyCode.F4, KeyCode.F5};
    static final KeyCode[] NUMBER_KEYS = {KeyCode.F6, KeyCode.F7, KeyCode.F8};

    private NotificationsSection() {}

    static void build(SettingsWindow w, List<Node> rows, List<SettingsWindow.Act> acts) {
        var c = w.hub.config;
        var several = w.hub.accounts.count() > 1;
        add(w, rows, acts, KeyCode.F2, "Notifications", "Cards, balloons and sounds", "Muted chats stay silent either way; incoming calls have their own choice below. "
                + "A card about something a program did with whatsappcli still shows.", c.notifications(), () -> c.notifications(!c.notifications()));
        for (var i = 0; i < PARTS.length; i++) {
            var part = PARTS[i][0];
            add(w, rows, acts, ALL_KEYS[i], PARTS[i][1], several ? "For all numbers" : "", PARTS[i][2], c.notifyGlobal(part), () -> c.notifyGlobal(part, !c.notifyGlobal(part)));
        }
        if (several) for (var i = 0; i < PARTS.length; i++) {
            var part = PARTS[i][0];
            var account = w.hub.account;
            add(w, rows, acts, NUMBER_KEYS[i], PARTS[i][1] + ", " + w.hub.title(), "For this number only", PARTS[i][2], !c.notifyOffFor(account, part),
                    () -> c.notifyOffFor(account, part, !c.notifyOffFor(account, part)));
        }
        Runnable next = () -> { c.nextCallNotice(); w.refresh(); };
        rows.add(SettingsWindow.clickable(row("Incoming calls: " + c.callNoticeLabel(), "A missed call always shows in its chat", "A click steps through the three. With nothing, answer on the phone.", calls(w, c), false), next));
        acts.add(new SettingsWindow.Act(KeyCode.F9, "Incoming calls", next));
    }

    static void add(SettingsWindow w, List<Node> rows, List<SettingsWindow.Act> acts, KeyCode key, String title, String sub, String more, boolean on, Runnable flip) {
        Runnable run = () -> { flip.run(); w.refresh(); };
        rows.add(SettingsWindow.clickable(row(title, Keys.say(key.getName() + ": ", "") + (on ? "On" : "Off") + (sub.isEmpty() ? "" : ". " + sub), more, toggle(on, run), false), run));
        acts.add(new SettingsWindow.Act(key, title, run));
    }

    static Node calls(SettingsWindow w, Config c) {
        var box = new HBox();
        box.getStyleClass().add("theme-switch");
        box.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        box.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        for (var choice : new String[][]{{"ring", "Card + ring"}, {"card", "Card only"}, {"none", "Nothing"}}) {
            var half = new javafx.scene.control.Label(choice[1]);
            half.getStyleClass().add("theme-choice");
            half.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            if (c.callNotice().equals(choice[0])) half.getStyleClass().add("on");
            half.setOnMouseClicked(e -> { e.consume(); c.callNotice(choice[0]); w.refresh(); });
            box.getChildren().add(half);
        }
        return box;
    }
}
