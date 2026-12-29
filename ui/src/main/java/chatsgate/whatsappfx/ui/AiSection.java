package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.ai.*;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;

import module java.base;

import static chatsgate.whatsappfx.ui.SettingsWindow.clickable;
import static chatsgate.whatsappfx.ui.SettingsWindow.row;

/**
 * Settings, AI replies: who drafts (one of four, or an address of the person's own), the model, the person's key, a test of both and
 * what every draft should keep to. The key goes straight to {@link AiKeys}; it is never shown again, nor any part of it.
 */
final class AiSection {

    /** The last answer of Test, per provider, with its time. */
    static final Map<AiProvider, String> TESTED = new ConcurrentHashMap<>();

    private AiSection() {}

    static void build(SettingsWindow w, List<Node> rows, List<SettingsWindow.Act> acts) {
        var c = w.hub.config;
        var t = AiTarget.of(c);
        var p = t.provider();
        var unsafe = AiKeys.unsafe();
        var has = AiKeys.has(p);
        if (unsafe != null) rows.add(row("Not possible on this system", unsafe, null, true));
        else rows.add(row(has ? "On" : "Off until you enter a key", "A draft is written for you; nothing is sent by itself",
                "In a chat, the button with the stars at the top (or its menu, AI reply) opens a pane where a draft is written. You read it, change it and press Send.", null, false));
        rows.add(clickable(row("Provider: " + p.label, "Who writes the drafts", "Each provider keeps its own key and model.", null, false), () -> provider(w)));
        if (p == AiProvider.OTHER) {
            var bad = AiTarget.addressProblem(c.aiAddress());
            rows.add(clickable(row("Address", (c.aiAddress().isBlank() ? "" : c.aiAddress() + ". ") + (bad == null ? "Any service with the same chat call as OpenAI's." : bad), null, bad != null), () -> address(w)));
            acts.add(new SettingsWindow.Act(KeyCode.F9, "Address", () -> address(w)));
        }
        rows.add(clickable(row("Model", t.model().isBlank() ? "None yet: enter the name your service gives it" : t.model() + (t.model().equals(p.model) ? " (the usual one)" : ""), null, t.model().isBlank()), () -> model(w)));
        if (unsafe == null) rows.add(clickable(row("Key", has ? "Entered" : "None yet." + (p.keysAt.isEmpty() ? "" : " Make one at " + p.keysAt),
                has ? "It is kept protected by " + (chatsgate.whatsappfx.wire.Os.MAC ? "the Mac's Keychain" : "Windows for your user account") + " and is not shown again. A new one replaces it."
                        : p.label + " may charge you for the key's use.", null, !has), () -> key(w)));
        if (has) rows.add(clickable(row("Test", TESTED.getOrDefault(p, "One very small request; no message goes with it"), "To see whether the key and the model work.", null, false), () -> test(w)));
        rows.add(clickable(row("Keep to this in every draft", c.aiInstruction().isBlank() ? "Nothing yet" : c.aiInstruction(), "For instance: Keep it short, answer in the language of the message.", null, false), () -> instruction(w)));
        rows.add(row("What goes out", "Only when you ask: that chat's last " + c.aiMessages() + " messages and your note",
                "The last text messages of that one chat (their number is changed in the pane), what you write in the pane, and the line above. "
                + "People are called Me and Them, or Person 1, Person 2; photos, files, other chats and phone numbers stay here. Before the first time you are asked.", null, false));
        acts.add(new SettingsWindow.Act(KeyCode.F2, "Provider", () -> provider(w)));
        acts.add(new SettingsWindow.Act(KeyCode.F3, "Model", () -> model(w)));
        if (unsafe == null) acts.add(new SettingsWindow.Act(KeyCode.F4, "Enter key", () -> key(w)));
        if (has) acts.add(new SettingsWindow.Act(KeyCode.F5, "Test", () -> test(w)));
        acts.add(new SettingsWindow.Act(KeyCode.F6, "Keep to this", () -> instruction(w)));
        if (has) acts.add(new SettingsWindow.Act(KeyCode.F10, "Remove key", () -> remove(w)));
    }

    static void provider(SettingsWindow w) {
        Ask.over(w.stage, "AI replies").head("Who writes the drafts").yes("Set")
                .chosen(AiTarget.of(w.hub.config).provider().label, Arrays.stream(AiProvider.values()).map(p -> p.label).toList())
                .ifPresent(label -> Arrays.stream(AiProvider.values()).filter(p -> p.label.equals(label)).forEach(p -> w.hub.config.aiProvider(p.id)));
        w.refresh();
    }

    static void model(SettingsWindow w) {
        var t = AiTarget.of(w.hub.config);
        Ask.over(w.stage, "AI replies").head("Model").text("The model's name as " + t.label() + " writes it." + (t.provider().model.isEmpty() ? "" : " Blank goes back to " + t.provider().model + "."))
                .yes("Set").typed(t.model(), 36, false).ifPresent(m -> { w.hub.config.aiModel(t.provider().id, m.strip().equals(t.provider().model) ? "" : m); TESTED.remove(t.provider()); });
        w.refresh();
    }

    /** Another address is another receiver: the key entered for the old one must not go to it. */
    static void address(SettingsWindow w) {
        var c = w.hub.config;
        Ask.over(w.stage, "AI replies").head("Address").text("The base address of the service, such as https://ai.example.com/v1").yes("Set").typed(c.aiAddress(), 44, false).map(String::strip).filter(a -> !a.equals(c.aiAddress())).ifPresent(a -> {
            var bad = AiTarget.addressProblem(a);
            if (bad != null) { w.say(bad); return; }
            var had = AiKeys.has(AiProvider.OTHER);
            var failed = AiKeys.remove(AiProvider.OTHER);
            if (failed != null) { w.say("Address unchanged: " + failed); return; }
            c.aiAddress(a);
            TESTED.remove(AiProvider.OTHER);
            w.say("Address set." + (had ? " The key was for the old address and is removed: enter the key for this one" + Keys.say(" (F4).", ".") : ""));
        });
        w.refresh();
    }

    static void key(SettingsWindow w) {
        var p = AiTarget.of(w.hub.config).provider();
        Ask.over(w.stage, "AI replies").head("Key for " + p.label).text("Paste your key (a right click pastes too). It is kept by the system's key store, not in a file.")
                .yes("Keep").typed("", 44, true).ifPresent(k -> {
            var bad = AiKeys.put(p, k);
            TESTED.remove(p);
            w.say(bad != null ? bad : Keys.say("Key kept. F5 tests it.", "Key kept. Test it next."));
        });
        w.refresh();
    }

    static void remove(SettingsWindow w) {
        var t = AiTarget.of(w.hub.config);
        var bad = AiKeys.remove(t.provider());
        TESTED.remove(t.provider());
        if (t.problem() == null) w.hub.config.aiAgreed(t.agreement(), false);
        w.say(bad != null ? bad : "The " + t.provider().label + " key is removed from this " + chatsgate.whatsappfx.wire.Os.DEVICE + ".");
        w.refresh();
    }

    static void instruction(SettingsWindow w) {
        Ask.over(w.stage, "AI replies").head("Keep to this in every draft").text("For instance: Keep it short, answer in the language of the message. Blank for nothing.")
                .yes("Set").width(560).typed(w.hub.config.aiInstruction(), 52, false).ifPresent(w.hub.config::aiInstruction);
        w.refresh();
    }

    static void test(SettingsWindow w) {
        var t = AiTarget.of(w.hub.config);
        w.say("Testing " + t.label() + " …");
        AiCall.test(t, (text, problem) -> {
            var said = (problem == null ? "It works: " + t.label() + " answered with " + t.model() + "." : problem) + " (" + LocalTime.now().withNano(0) + ")";
            TESTED.put(t.provider(), said);
            Platform.runLater(() -> { w.say(said); w.refresh(); });
        });
    }
}
