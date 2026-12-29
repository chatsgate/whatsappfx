package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.transcribe.AfterCall;
import chatsgate.whatsappfx.daemon.transcribe.KeyFiles;
import chatsgate.whatsappfx.daemon.transcribe.KeyTest;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;

import module java.base;

import static chatsgate.whatsappfx.ui.SettingsWindow.row;
import static chatsgate.whatsappfx.ui.SettingsWindow.toggle;

/**
 * Settings, Calls and transcription: calls on this PC, live transcription, recording and hand corrections (switches), the language,
 * the names to spell right, and for Deepgram and Groq where their keys come from and how many are usable, a test of them, and the
 * keys folder. Keys are added, switched off and removed in speechfx's own key manager (F9); this section never shows a key or any part of one.
 */
final class CallsSection {

    static final Map<String, String> LANGUAGES = languages();
    /** The last answer of Test, per provider, with its time. */
    static final Map<String, String> TESTED = new ConcurrentHashMap<>();
    /** The status lines, read again at most every five seconds (the section is redrawn every two). */
    static final Map<String, String> STATUS = new ConcurrentHashMap<>();
    static volatile long statusAt;

    private CallsSection() {}

    static void build(SettingsWindow w, List<Node> rows, List<SettingsWindow.Act> acts) {
        var c = w.hub.config;
        var missing = KeyHelp.missing(c);
        if (missing != null) {
            var manage = new Button("Manage keys…");
            manage.setOnAction(e -> manageKeys(w));
            rows.add(row(missing, "Add a key with Manage keys", KeyHelp.WHAT, manage, true));
        }
        var noGroq = c.transcribeAfter() ? AfterCall.cannotWhy(c) : null;
        if (noGroq != null) {
            var manage = new Button("Manage keys…");
            manage.setOnAction(e -> manageKeys(w));
            rows.add(row("After the call needs a Groq key", noGroq, KeyHelp.WHAT, manage, true));
        }
        var live = !"off".equals(c.callsMode());
        var forced = System.getenv("WHATSAPPFX_CALLS") != null && !System.getenv("WHATSAPPFX_CALLS").isBlank();
        rows.add(SettingsWindow.clickable(row("Calls on this " + chatsgate.whatsappfx.wire.Os.DEVICE, live ? "On: one-to-one voice calls ring here" : "Off: every call is left to the phone",
                (live ? "F7 on the call card answers, F7 in a chat calls. Group and video calls stay on the phone." : "This " + chatsgate.whatsappfx.wire.Os.DEVICE + " sends nothing for calls.")
                + (forced ? " Set by WHATSAPPFX_CALLS for this run." : " A change takes effect when WhatsappFx starts again."),
                toggle(live, () -> calls(w, live)), !live), () -> calls(w, live)));
        var after = c.transcribeAfter();
        rows.add(SettingsWindow.clickable(row("Transcription: " + (!c.callTranscription() ? "off" : after ? "after the call" : "live"),
                !c.callTranscription() ? "A call can still turn it on" : after ? "Written by Groq when the call ends; tell the other person"
                        : "The audio goes to Deepgram and Groq; tell the other person",
                (!c.callTranscription() ? "Off; {F6 in a call window|the call window} still turns live transcription on for that call. {F3 (or a click)|A click} goes to live, then after the call, then off."
                : after ? "After the call: nothing appears during the call; when it ends, the recording is transcribed sentence by sentence by Groq and the transcript is saved with it. The call is recorded for this even when Call recording is off, and that copy is then removed. {F6 in a call window|The call window} still turns live transcription on for that call. {F3 (or a click)|A click} goes to off."
                : "Live: the words appear in the call window as they are spoken, for every call answered or placed here. {F3 (or a click)|A click} goes to after the call.")
                + (after ? "" : " The audio of both sides goes to Deepgram for the live text and each sentence to Groq for a second pass, with the names below so they are spelled right" + (c.transcriptionVerbatim() ? " (used only where it says nearly the same words; transcriptionVerbatim in the settings file)" : "") + ".")
                + " The text is kept in the transcripts folder and beside the recording. Laws in many places require telling the other person.",
                toggle(c.callTranscription(), () -> flip(w, () -> cycle(w))), false), () -> flip(w, () -> cycle(w))));
        rows.add(SettingsWindow.clickable(row("Call recording", c.callAudioRecord() ? "On: both voices are saved; tell the other person" : "Off",
                "Both voices of every call answered or placed here, filed with the chat's attachments next to the transcript, whether or not it is transcribed. 'whatsappcli call-audio delete' removes recordings later; transcripts stay. Laws in many places require telling the other person.",
                toggle(c.callAudioRecord(), () -> flip(w, () -> c.callAudioRecord(!c.callAudioRecord()))), false), () -> flip(w, () -> c.callAudioRecord(!c.callAudioRecord()))));
        rows.add(SettingsWindow.clickable(row("Correct transcripts by hand", c.transcriptCorrections() ? "On" : "Off", "{F7 in the call window|The call window} lets you fix the words of a line; the machine's own text is kept beside yours.",
                toggle(c.transcriptCorrections(), () -> flip(w, () -> c.transcriptCorrections(!c.transcriptCorrections()))), false), () -> flip(w, () -> c.transcriptCorrections(!c.transcriptCorrections()))));
        rows.add(SettingsWindow.clickable(row("Language", LANGUAGES.getOrDefault(c.transcriptionLanguage(), c.transcriptionLanguage()), "Auto lets both services find it, also when a call mixes languages.", null, false), () -> language(w)));
        var names = c.transcriptionVocabulary();
        rows.add(SettingsWindow.clickable(row("Names to spell right", names.isEmpty() ? "None of your own yet" : String.join(", ", names),
                "Sent with every call, after the other person's name and before the names of your 30 busiest chats.", null, false), () -> names(w)));
        status(w);
        for (var p : KeyFiles.PROVIDERS) {
            var test = TESTED.get(p);
            var line = STATUS.getOrDefault(p, "");
            rows.add(SettingsWindow.clickable(row(p.equals("deepgram") ? "Deepgram: the live text" : "Groq: the second pass (and the live text when Deepgram fails)",
                    "Keys: " + line + (test == null ? "" : ". Last test: " + test), null, line.startsWith("no ")), () -> test(w)));
        }
        rows.add(SettingsWindow.clickable(row("Keys folder", String.valueOf(KeyFiles.folder(c)), "The speechfx key files every speech tool of this " + chatsgate.whatsappfx.wire.Os.DEVICE + " shares. A click opens speechfx's key manager on them: add a key, switch one off or on, remove one; a key is never shown.", null, false), () -> manageKeys(w)));
        acts.add(new SettingsWindow.Act(KeyCode.F2, "Calls on/off", () -> calls(w, live)));
        acts.add(new SettingsWindow.Act(KeyCode.F3, "Transcription: off / live / after", () -> flip(w, () -> cycle(w))));
        acts.add(new SettingsWindow.Act(KeyCode.F4, "Recording on/off", () -> flip(w, () -> c.callAudioRecord(!c.callAudioRecord()))));
        acts.add(new SettingsWindow.Act(KeyCode.F5, "Corrections on/off", () -> flip(w, () -> c.transcriptCorrections(!c.transcriptCorrections()))));
        acts.add(new SettingsWindow.Act(KeyCode.F6, "Language", () -> language(w)));
        acts.add(new SettingsWindow.Act(KeyCode.F7, "Names", () -> names(w)));
        acts.add(new SettingsWindow.Act(KeyCode.F8, "Test keys", () -> test(w)));
        acts.add(new SettingsWindow.Act(KeyCode.F9, "Manage keys…", () -> manageKeys(w)));
    }

    static void manageKeys(SettingsWindow w) {
        var failed = KeyHelp.manage(w.stage, KeyFiles.folder(w.hub.config), () -> {
            statusAt = 0;
            w.say("Keys read again from the keys folder.");
            w.refresh();
        });
        if (failed != null) w.say(failed);
    }

    /** Off goes to live, live to after the call, after the call to off; takes effect with the next call. */
    static void cycle(SettingsWindow w) {
        var c = w.hub.config;
        if (!c.callTranscription()) {
            c.transcriptionWhen("live");
            c.callTranscription(true);
        } else if (c.transcriptionWhen().equals("live")) c.transcriptionWhen("after");
        else c.callTranscription(false);
        var why = c.transcribeAfter() ? AfterCall.cannotWhy(c) : null;
        if (why != null) w.say(why);
    }

    static void flip(SettingsWindow w, Runnable change) {
        change.run();
        w.refresh();
    }

    static void calls(SettingsWindow w, boolean live) {
        w.hub.config.calls(live ? "off" : "live");
        w.say("Calls " + (live ? "off" : "on") + " from the next start of WhatsappFx (tray menu, Quit, then start it again).");
        w.refresh();
    }

    static void status(SettingsWindow w) {
        var now = System.currentTimeMillis();
        if (now - statusAt < 5000 && STATUS.size() == KeyFiles.PROVIDERS.size()) return;
        statusAt = now;
        for (var p : KeyFiles.PROVIDERS) STATUS.put(p, KeyFiles.status(p, KeyFiles.folder(w.hub.config)));
    }

    static void test(SettingsWindow w) {
        w.say("Testing the keys (a small signed-in request to each service, no audio) …");
        var folder = KeyFiles.folder(w.hub.config);
        Thread.ofVirtual().name("wa-keytest").start(() -> {
            var at = java.time.LocalTime.now().withNano(0);
            for (var p : KeyFiles.PROVIDERS) TESTED.put(p, KeyTest.run(p, folder) + " (" + at + ")");
            Platform.runLater(() -> { statusAt = 0; w.say("Tested: see the Deepgram and Groq rows."); w.refresh(); });
        });
    }

    static void language(SettingsWindow w) {
        var c = w.hub.config;
        Ask.over(w.stage, "Calls").head("Language of calls").yes("Set").chosen(LANGUAGES.getOrDefault(c.transcriptionLanguage(), LANGUAGES.get("auto")), LANGUAGES.values()).ifPresent(label -> LANGUAGES.forEach((code, l) -> { if (l.equals(label)) c.transcriptionLanguage(code); }));
        w.refresh();
    }

    static void names(SettingsWindow w) {
        var c = w.hub.config;
        Ask.over(w.stage, "Calls").head("Names to spell right").text("Names and words, separated by commas: people, places, terms of your own.")
                .yes("Save").width(560).typed(String.join(", ", c.transcriptionVocabulary()), 52, false).ifPresent(v -> c.transcriptionVocabulary(Arrays.stream(v.split(",")).map(String::strip).filter(s -> !s.isEmpty()).distinct().toList()));
        w.refresh();
    }

    static Map<String, String> languages() {
        var m = new LinkedHashMap<String, String>();
        m.put("auto", "Auto (found by the services)");
        for (var code : List.of("en", "hi", "ta", "te", "kn", "ml", "mr", "gu", "bn", "pa", "ur", "ne", "si", "es", "fr", "de", "it", "pt", "nl", "ru", "uk", "ar", "fa", "tr", "id", "ms", "sw", "zh", "ja", "ko"))
            m.put(code, Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH) + " (" + code + ")");
        return m;
    }
}
