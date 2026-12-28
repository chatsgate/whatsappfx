package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.transcribe.ApiKeys;
import chatsgate.whatsappfx.daemon.transcribe.KeyFiles;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import speechfx.dictation.SpeechKeys;
import speechfx.dictation.controls.SpeechKeysDialog;

import module java.base;

/** What to say, and offer, when there is no key for a speech service. */
public final class KeyHelp {

    public static final String WHAT = "A key is a long password for your own account at a speech service; paste it in Manage keys. "
            + "Deepgram (live words, dictation): sign up at console.deepgram.com and create an API key. "
            + "Groq (second pass on calls): console.groq.com, API Keys. Check their prices there.";

    private KeyHelp() {}

    /** What calls go without for lack of keys, or null when nothing is missing (or transcription is local). */
    public static String missing(Config c) {
        if (c.transcriptionProvider().equals("local")) return null;
        var folder = KeyFiles.folder(c);
        return missing(!ApiKeys.load("deepgram", folder).isEmpty(), !ApiKeys.load("groq", folder).isEmpty());
    }

    static String missing(boolean deepgram, boolean groq) {
        if (deepgram && groq) return null;
        if (deepgram) return "No Groq key: second pass off";
        if (groq) return "No Deepgram key: live words off (Groq writes each sentence once it is finished)";
        return "No Deepgram key: live transcription off; no Groq key: second pass off";
    }

    /** True when no service that dictation can use has a key. */
    static boolean noDictationKey() {
        return SpeechKeys.PROVIDERS.stream().allMatch(p -> SpeechKeys.all(p).isEmpty());
    }

    /** Runs {@code start}, or explains that there is no key. FX thread. */
    public static void dictate(Window owner, Runnable start) {
        if (!noDictationKey()) { start.run(); return; }
        if (!Ask.over(owner, "Dictation needs a key").head("No Deepgram key: dictation is off").text(WHAT).yes("Manage keys…").no("Close").width(500).confirmed()) return;
        var failed = manage(owner, ApiKeys.defaultFolder(), () -> {});
        if (failed != null) Ask.over(owner, "Manage keys").head(failed).yes("Close").show();
    }

    /** The key manager is speechfx's own window: it gets the theme's colours, the shared controls and a title bar painted to match. */
    private static void dress(Window d, Window owner) {
        var colour = Look.colour(owner);
        if (d.getScene() == null || d.getScene().getRoot() == null) return;
        d.getScene().getStylesheets().addAll(chatsgate.whatsappfx.ui.theme.Scale.sheets());
        d.getScene().getRoot().setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(colour));
        if (d instanceof javafx.stage.Stage s && s.isShowing()) Look.titleBar(s, colour, chatsgate.whatsappfx.ui.theme.Theme.dark());
    }

    /** speechfx's key manager (PRP 0012) on {@code folder}, Deepgram and Groq only; {@code closed} runs when it closes. Null, or why it did not open. */
    public static String manage(Window owner, Path folder, Runnable closed) {
        var before = Set.copyOf(Window.getWindows());
        try {
            SpeechKeysDialog.open(owner, folder, List.of(SpeechKeys.DEEPGRAM, SpeechKeys.GROQ));
        } catch (LinkageError | RuntimeException e) {
            return "The key manager did not open: " + e.getMessage();
        }
        Window.getWindows().stream().filter(x -> !before.contains(x)).findFirst().ifPresent(d -> {
            d.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> closed.run());
            dress(d, owner);
        });
        return null;
    }
}
