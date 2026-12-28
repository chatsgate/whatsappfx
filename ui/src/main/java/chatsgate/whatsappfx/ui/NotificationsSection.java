package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import javafx.scene.Node;
import javafx.scene.control.Button;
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
        add(w, rows, acts, KeyCode.F2, "Notifications", "Cards, balloons and sounds. Muted chats stay silent either way; incoming calls have their own choice below. "
                + "A card about something a program did with whatsappcli still shows.", c.notifications(), () -> c.notifications(!c.notifications()));
        for (var i = 0; i < PARTS.length; i++) {
            var part = PARTS[i][0];
            add(w, rows, acts, ALL_KEYS[i], PARTS[i][1], PARTS[i][2] + (several ? ", for all numbers" : ""), c.notifyGlobal(part), () -> c.notifyGlobal(part, !c.notifyGlobal(part)));
        }
        if (several) for (var i = 0; i < PARTS.length; i++) {
            var part = PARTS[i][0];
            var account = w.hub.account;
            add(w, rows, acts, NUMBER_KEYS[i], PARTS[i][1] + ", " + w.hub.title(), "For this number only", !c.notifyOffFor(account, part),
                    () -> c.notifyOffFor(account, part, !c.notifyOffFor(account, part)));
        }
        Runnable next = () -> { c.nextCallNotice(); w.refresh(); };
        rows.add(SettingsWindow.clickable(row("Incoming calls: " + c.callNoticeLabel(), "{F9 steps|A click steps} through the three. With nothing, answer on the phone; a missed call still shows in its chat.", calls(w, c), false), next));
        acts.add(new SettingsWindow.Act(KeyCode.F9, "Incoming calls", next));
    }

    static void add(SettingsWindow w, List<Node> rows, List<SettingsWindow.Act> acts, KeyCode key, String title, String sub, boolean on, Runnable flip) {
        Runnable run = () -> { flip.run(); w.refresh(); };
        rows.add(SettingsWindow.clickable(row(title, key.getName() + ": " + (on ? "on. " : "off. ") + sub, toggle(on, run), false), run));
        acts.add(new SettingsWindow.Act(key, title, run));
    }

    static Node calls(SettingsWindow w, Config c) {
        var box = new HBox(4);
        for (var choice : new String[][]{{"ring", "Card + ring"}, {"card", "Card only"}, {"none", "Nothing"}}) {
            var b = new Button((c.callNotice().equals(choice[0]) ? "● " : "") + choice[1]);
            b.setMinWidth(Button.USE_PREF_SIZE);
            b.setFocusTraversable(false);
            b.setOnAction(e -> { c.callNotice(choice[0]); w.refresh(); });
            box.getChildren().add(b);
        }
        return box;
    }
}
