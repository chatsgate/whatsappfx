package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.ui.chat.ChatWindow;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;

import module java.base;

/** The two switches of Settings, General, for the line along the bottom of the chats window (PRP 002D); both off by default. */
final class BottomBarRows {

    private BottomBarRows() {}

    static void add(SettingsWindow w, List<Node> rows, List<SettingsWindow.Act> acts) {
        var c = w.hub.config;
        Runnable keys = () -> { c.showKeys(!c.showKeys()); changed(w); };
        Runnable memory = () -> { c.showMemory(!c.showMemory()); changed(w); };
        rows.add(SettingsWindow.clickable(SettingsWindow.row("Show the keys", "The names of the keys, in every window: the line under the chats (F1 Settings, F2 Search ...) and the key on buttons and cards. The keys work whether they are shown or not, and a tooltip always names its key", SettingsWindow.toggle(c.showKeys(), keys), false), keys));
        rows.add(SettingsWindow.clickable(SettingsWindow.row("Show memory use at the bottom", "How much memory the app uses now, under the chats; a click on it frees memory", SettingsWindow.toggle(c.showMemory(), memory), false), memory));
        acts.add(new SettingsWindow.Act(KeyCode.F2, "Keys shown / hidden", keys));
        acts.add(new SettingsWindow.Act(KeyCode.F3, "Memory line on/off", memory));
    }

    private static void changed(SettingsWindow w) {
        ChatWindow.bottomChanged();
        Keys.changed();
        w.refresh();
    }
}
