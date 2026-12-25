package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.call.LiveCalls;
import chatsgate.whatsappfx.daemon.call.QuietTest;
import chatsgate.whatsappfx.daemon.call.SoundList;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.input.KeyCode;

import module java.base;

import static chatsgate.whatsappfx.ui.SettingsWindow.*;

/**
 * Settings, Sound: the microphone and the speaker of calls, the device that rings and chimes, and the quiet test. The system default
 * is always the first choice; the app never changes Windows' own devices or volume.
 */
final class SoundSection {

    static final String DEFAULT = "System default";
    /** The devices of this PC, read again at most every five seconds, off the FX thread; null until the first answer. */
    static volatile List<String> microphones, speakers;
    static volatile long readAt;

    private SoundSection() {}

    static void build(SettingsWindow w, List<Node> rows, List<Act> acts) {
        var c = w.hub.config;
        read(w);
        device(w, rows, acts, KeyCode.F2, "Microphone", "for calls and voice messages", c.callMicrophone(), microphones, v -> { c.callMicrophone(v); LiveCalls.deviceChosen(true); });
        device(w, rows, acts, KeyCode.F3, "Speaker", "for calls: the other person, and the tone while their phone rings", c.callSpeaker(), speakers, v -> { c.callSpeaker(v); LiveCalls.deviceChosen(false); Sound.sample(v); });
        device(w, rows, acts, KeyCode.F4, "Ringing", "for incoming calls, the chime of a new message and the other short sounds", c.ringDevice(), speakers, v -> { c.ringDevice(v); Sound.sample(v); });
        var on = c.quietTest();
        Runnable quiet = () -> { quiet(c); w.refresh(); };
        rows.add(clickable(row("Quiet test" + (on ? ": on until " + until(c) : ""), (on ? "Calls and messages between your own numbers here make no sound, use no microphone and open no window or card. F6 ends it."
                : "Off. For trying things out while you work: calls and messages between your own numbers here make no sound, use no microphone and open no window or card, for " + QuietTest.DEFAULT_HOURS + " hours.")
                + " Everyone else reaches you as always.", toggle(on, quiet), on), quiet));
        acts.add(new Act(KeyCode.F6, "Quiet test on/off", quiet));
    }

    static void device(SettingsWindow w, List<Node> rows, List<Act> acts, KeyCode key, String title, String what, String chosen, List<String> there, Consumer<String> set) {
        var gone = !chosen.isBlank() && there != null && !connected(chosen, there);
        Runnable run = () -> choose(w, title, chosen, title.equals("Microphone"), set);
        rows.add(clickable(row(title, name(chosen) + (gone ? ", not connected now: the system default is used until it is back. " : ", ") + (gone ? "This is " : "") + what + ". " + key.getName() + " or a click changes it.", null, gone), run));
        acts.add(new Act(key, title, run));
    }

    static String name(String chosen) { return chosen.isBlank() ? DEFAULT : chosen; }

    static boolean connected(String chosen, List<String> there) {
        var wanted = chosen.toLowerCase(Locale.ROOT);
        return there.stream().anyMatch(d -> d.toLowerCase(Locale.ROOT).contains(wanted));
    }

    static void quiet(Config c) { c.quietTest(c.quietTest() ? 0 : QuietTest.DEFAULT_HOURS); }

    static String until(Config c) { return CliAccessWindow.until(c.quietTestUntil()); }

    static void read(SettingsWindow w) {
        var now = System.currentTimeMillis();
        if (now - readAt < 5000) return;
        readAt = now;
        Thread.ofVirtual().name("wa-sound-devices").start(() -> {
            var first = speakers == null;
            microphones = SoundList.microphones();
            speakers = SoundList.speakers();
            if (first) Platform.runLater(w::refresh);
        });
    }

    static void choose(SettingsWindow w, String title, String chosen, boolean microphone, Consumer<String> set) {
        w.say("Looking for the devices …");
        Thread.ofVirtual().name("wa-sound-devices").start(() -> {
            var there = microphone ? SoundList.microphones() : SoundList.speakers();
            Platform.runLater(() -> {
                w.say("");
                var all = new LinkedHashSet<>(List.of(DEFAULT));
                all.addAll(there);
                var now = there.stream().filter(d -> !chosen.isBlank() && connected(chosen, List.of(d))).findFirst().orElse(DEFAULT);
                var d = new ChoiceDialog<>(now, all);
                d.initOwner(w.stage);
                d.setTitle(title);
                d.setHeaderText("Up and Down choose, Enter sets it, Esc leaves it as it is.");
                d.showAndWait().ifPresent(v -> set.accept(v.equals(DEFAULT) ? "" : v));
                w.refresh();
            });
        });
    }
}
