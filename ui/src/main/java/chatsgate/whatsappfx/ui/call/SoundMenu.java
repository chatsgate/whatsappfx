package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.call.LiveCalls;
import chatsgate.whatsappfx.daemon.call.SoundList;
import javafx.application.Platform;
import javafx.scene.control.*;

import module java.base;

/**
 * F12 in the call window: the microphones and speakers of this PC, the one in use marked. Up, Down and Enter choose, Esc leaves it.
 * The call moves to the chosen one at once, and it stays the choice for later calls.
 */
final class SoundMenu {

    private SoundMenu() {}

    static void show(CallWindow w) {
        var c = w.setup.config;
        if (c == null || !w.session.phase().live()) return;
        Thread.ofVirtual().name("call-sound-menu").start(() -> {
            var mics = SoundList.microphones();
            var speakers = SoundList.speakers();
            Platform.runLater(() -> {
                if (w.closed) return;
                var m = menu(c, mics, speakers);
                m.setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(w.setup.colour));
                m.show(w.stage, w.stage.getX() + 24, w.stage.getY() + w.stage.getHeight() / 3);
            });
        });
    }

    static ContextMenu menu(Config c, List<String> mics, List<String> speakers) {
        var m = new ContextMenu();
        part(m, "Microphone", mics, c.callMicrophone(), v -> { c.callMicrophone(v); LiveCalls.deviceChosen(true); });
        m.getItems().add(new SeparatorMenuItem());
        part(m, "Speaker", speakers, c.callSpeaker(), v -> { c.callSpeaker(v); LiveCalls.deviceChosen(false); });
        return m;
    }

    static void part(ContextMenu m, String title, List<String> there, String chosen, Consumer<String> set) {
        var head = new MenuItem(title);
        head.setDisable(true);
        m.getItems().add(head);
        var group = new ToggleGroup();
        item(m, group, "System default", chosen.isBlank(), () -> set.accept(""));
        for (var d : there) item(m, group, d, d.equalsIgnoreCase(chosen), () -> set.accept(d));
        if (!chosen.isBlank() && there.stream().noneMatch(chosen::equalsIgnoreCase)) item(m, group, chosen, true, () -> {});
    }

    static void item(ContextMenu m, ToggleGroup group, String text, boolean on, Runnable run) {
        var i = new RadioMenuItem(text);
        i.setMnemonicParsing(false);
        i.setToggleGroup(group);
        i.setSelected(on);
        i.setOnAction(e -> run.run());
        m.getItems().add(i);
    }
}
