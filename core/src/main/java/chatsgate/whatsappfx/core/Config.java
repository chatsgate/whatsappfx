package chatsgate.whatsappfx.core;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import chatsgate.whatsappfx.wire.Paths2;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * User settings. Intent a human might edit, so TOML rather than JSON.
 *
 * <p>Fields are read directly: the accessors here are fluent, and Jackson's bean discovery finds no
 * {@code getX()} to work from, which silently produced an empty file rather than an error.
 */
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE)
@JsonIgnoreProperties(ignoreUnknown = true)
public final class Config {

    String account = "";
    String deviceName = "WhatsappFx";
    boolean fullSync = true;
    int syncDays = 3650;
    int quotaMb = 10240;

    /** Attachments are off everywhere until a chat is named — a shared drive is not a dumping ground. */
    String defaultMediaPolicy = "off";
    List<String> mediaAllow = new ArrayList<>();

    /**
     * Where attachments are filed. Blank means {@code media} under the app's home folder. A synced or shared drive
     * suits it: the sync client owns nothing else of this app. Set in the settings window (F9) or in this file.
     */
    String mediaFolder = "";

    /** Per-event sound override: event name (message-in, message-sent, call-ring, call-ringback, call-end, notification) to an audio file (.wav). Beats the imported file. */
    java.util.Map<String, String> sounds = new java.util.LinkedHashMap<>();

    /** The program chosen to open a kind of file, by its extension ("m4a", "md"); a kind not named here opens with the system's. */
    java.util.Map<String, String> openWith = new java.util.LinkedHashMap<>();

    /** Bills are small. A chat-export zip is not a bill, and one of those blocks everything behind it. */
    int maxAttachmentMb = 50;

    /** Rare enough that a human would not reach for it, which is the point of a bot's mark. */
    String reactionEmoji = "🧮";
    int idleLockPromptMinutes = 60;
    /** Once a day the counts of what went wrong go to our server, without names, numbers or messages (daemon.BugReports). */
    boolean bugReports = true;

    /** Calling code (no plus, e.g. "44") for address-book numbers written the national way, with a trunk 0. Blank: such numbers are skipped. */
    String googleDefaultCountry = "";
    /** Also read "other contacts" (people only emailed) from Google; asked for when an account is added. */
    boolean googleOtherContacts = false;

    /**
     * Calls from this PC: "live" (the default: one-to-one voice calls are answered and placed here), "off" (every call is left to the
     * phone; the connector then sends nothing for calls), or "stub" (a pretend engine, for working on the call window). The environment
     * variable WHATSAPPFX_CALLS overrides it. Read at start.
     */
    String calls = "live";
    /**
     * The microphone and the speaker for calls, and the device that rings and chimes, by name or a part of it; blank is the system
     * default, which also stands in for one that is not connected. Chosen in Settings, Sound, or during a call (F12).
     */
    String callMicrophone = "";
    String callSpeaker = "";
    String ringDevice = "";
    /** The quiet test (daemon.call.QuietTest) is on until then, in epoch milliseconds; 0 is off. */
    long quietTestUntil = 0;
    /**
     * For trying calls with no one at the PC: a WAV the microphone plays over and over, and a WAV the other side is recorded to, in place
     * of the devices; {account} and {callid} are filled in. Blank (the default) is the device. WHATSAPPFX_CALL_MIC_WAV / WHATSAPPFX_CALL_SPEAKER_WAV win.
     * Only ever used for a call between two numbers linked in this app: a call with anyone else gets the real devices.
     */
    String callMicWav = "";
    String callSpeakerWav = "";
    /**
     * Live transcription of calls, ON by default. Both voices of a call go to Deepgram for the live text and each finished sentence to
     * Groq for a more accurate second pass (transcriptionProvider = "local" keeps it on this PC). The text is kept under transcripts/ in
     * the data folder. Recording laws in many places require telling the other person. F6 in the call window turns it on or off for that call.
     */
    boolean callTranscription = true;
    /**
     * When a call is transcribed: "live" (the default: the words appear in the call window as they are spoken) or "after" (nothing
     * during the call; once it ends the recording is transcribed, sentence by sentence by Groq's Whisper, or by the local engine, and
     * the transcript is saved the same way). After the call uses the call's own recording, which is made for it even when Call
     * recording is off, and then removed. F6 in the call window still turns live transcription on for that call.
     */
    String transcriptionWhen = "live";
    /** "deepgram": Deepgram live, Groq's Whisper for each sentence, the local engine when they fail. "local": only the engine on this PC. */
    String transcriptionProvider = "deepgram";
    /** The second pass by Groq; off keeps Deepgram's text. */
    boolean transcriptionEnhance = true;
    /** The second pass replaces the live text only when it says nearly the same words. */
    boolean transcriptionVerbatim = true;
    /** "auto" (Deepgram's multilingual mode, Whisper detects), or a language code such as "en" or "hi". */
    String transcriptionLanguage = "auto";
    String deepgramModel = "nova-3";
    String groqModel = "whisper-large-v3";
    /**
     * The folder of the key files the PC's speech tools share (deepgram_keys.xml, groq_keys.xml); blank is speechfx/keys in the home
     * folder. Environment DEEPGRAM_API_KEY / GROQ_API_KEY win. Keys themselves never go in this file.
     */
    String transcriptionKeysFolder = "";
    /**
     * Names and words the speech services should spell right on every call (people, places, terms of your own), sent with the call's
     * audio together with the other person's name and the names of the chats used most. Empty by default.
     */
    List<String> transcriptionVocabulary = new ArrayList<>();
    /** Correcting words of a transcript by hand in the call window (F7 there). Off by default. */
    boolean transcriptCorrections = false;
    /**
     * Every call answered or placed on this PC is recorded, both voices (left: this PC, right: the other side), whether or not it is
     * transcribed: kept under calls/ in the data folder while it lasts, then made compact with ffmpeg and filed next to the attachments,
     * with the transcript beside it. 'whatsappcli call-audio delete' removes recordings later; transcripts stay.
     */
    boolean callAudioRecord = true;
    /** Keep the compact copy under calls/ too, not only the one filed with the attachments. */
    boolean callAudioKeepLocal = true;
    /** The sherpa-onnx offline websocket server program, and the folder of a transducer model (encoder, decoder, joiner, tokens). Environment WHATSAPPFX_STT_SERVER / WHATSAPPFX_STT_MODEL win. */
    String transcriptionServer = "";
    String transcriptionModel = "";
    /** "light" (the default) or "dark", for every window and number; switched in Settings, General (F6) and in the tray menu. */
    String theme = "light";
    /** The coloured frame around the chat in the chats window, in pixels (0 to 24); the title bar and its buttons never move with it. */
    int frameThickness = 8;
    /** The line along the bottom of the chats window: the F-keys, and what the app uses of memory. Both off: the keys work all the same. */
    boolean showKeys = false;
    boolean showMemory = false;

    /** Desktop notices, for every number: message cards, tray balloons and sounds are three separate choices. Muted chats stay silent regardless. */
    boolean notifications = true;
    boolean notifyCards = true;
    boolean notifyBalloons = true;
    boolean notifySounds = true;
    /** Per number (its account name): the parts turned off for that number only, comma-separated from cards, balloons, sounds. */
    java.util.Map<String, String> notifyOff = new java.util.LinkedHashMap<>();
    /** What an incoming call does: "ring" (card and ring), "card" (card only) or "none". A missed-call row still appears in the chat. */
    String callNotice = "ring";

    /**
     * AI replies (the pane at the right of a chat): who drafts ("groq", "openai", "gemini", "anthropic", "other"), the model per
     * provider (absent: the provider's default), the address of "other", what every draft should keep to, and how many of the last
     * messages go along. The keys are never here (core.ai.AiKeys). {@code aiAgreed}: whom the person has said yes to sending messages to.
     */
    String aiProvider = "groq";
    java.util.Map<String, String> aiModels = new java.util.LinkedHashMap<>();
    String aiAddress = "";
    String aiInstruction = "";
    int aiMessages = 20;
    List<String> aiAgreed = new ArrayList<>();

    public static Config load() {
        var f = Paths2.configFile();
        try {
            var legacy = Paths2.legacyConfigFile();
            if (!Files.exists(f) && Files.exists(legacy)) {
                Files.move(legacy, f);
                Log.info("settings renamed: " + legacy.getFileName() + " -> " + f.getFileName());
            }
            if (!Files.exists(f)) {
                var fresh = new Config();
                fresh.save();
                return fresh;
            }
            return new TomlMapper().readValue(Files.readString(f), Config.class);
        } catch (IOException e) {
            Log.warn("config unreadable, using defaults: " + e.getMessage());
            return new Config();
        }
    }

    public void save() {
        try {
            var f = Paths2.configFile();
            Files.createDirectories(f.getParent());
            ObjectMapper m = new TomlMapper();
            Files.writeString(f, m.writerWithDefaultPrettyPrinter().writeValueAsString(this));
        } catch (IOException e) {
            Log.warn("config not saved: " + e.getMessage());
        }
    }

    public String account() { return account; }
    public void account(String v) { account = v; }
    public String deviceName() { return deviceName; }
    public boolean fullSync() { return fullSync; }
    public int syncDays() { return syncDays; }
    public int quotaMb() { return quotaMb; }
    public String defaultMediaPolicy() { return defaultMediaPolicy; }
    public List<String> mediaAllow() { return mediaAllow; }
    public java.util.Map<String, String> sounds() { return sounds == null ? java.util.Map.of() : sounds; }
    public synchronized String openWith(String extension) { return openWith == null ? null : openWith.get(extension); }

    /** null or blank: back to the system's program. */
    public synchronized void openWith(String extension, String program) {
        if (openWith == null) openWith = new java.util.LinkedHashMap<>();
        if (program == null || program.isBlank()) openWith.remove(extension);
        else openWith.put(extension, program);
        save();
    }

    public String mediaFolder() { return mediaFolder == null ? "" : mediaFolder; }

    /** Saves at once: the folder is a person's decision made in the window, not something to lose on a crash. */
    public synchronized void mediaFolder(String v) {
        mediaFolder = v == null ? "" : v.strip();
        save();
    }

    /** The folder attachments are filed under, the setting or its default. */
    public java.nio.file.Path mediaRoot() {
        var v = mediaFolder();
        return v.isBlank() ? Paths2.home().resolve("media") : java.nio.file.Path.of(v.strip());
    }

    public int maxAttachmentMb() { return maxAttachmentMb; }
    public String reactionEmoji() { return reactionEmoji; }
    public int idleLockPromptMinutes() { return idleLockPromptMinutes; }
    public boolean bugReports() { return bugReports; }
    public synchronized void bugReports(boolean on) { bugReports = on; save(); }
    public String googleDefaultCountry() { return googleDefaultCountry == null ? "" : googleDefaultCountry; }
    public synchronized void googleDefaultCountry(String v) { googleDefaultCountry = v == null ? "" : v.strip(); save(); }
    public boolean googleOtherContacts() { return googleOtherContacts; }
    /** live (the default), off or stub; the environment wins over the file. A value it does not know is off. */
    public String callsMode() {
        var env = System.getenv("WHATSAPPFX_CALLS");
        var v = (env != null && !env.isBlank() ? env : calls == null || calls.isBlank() ? "live" : calls).strip().toLowerCase(java.util.Locale.ROOT);
        return v.equals("live") || v.equals("stub") ? v : "off";
    }
    public String callMicrophone() { return callMicrophone == null ? "" : callMicrophone.strip(); }
    public synchronized void callMicrophone(String v) { callMicrophone = v == null ? "" : v.strip(); save(); }
    public synchronized void callSpeaker(String v) { callSpeaker = v == null ? "" : v.strip(); save(); }
    public String ringDevice() { return ringDevice == null ? "" : ringDevice.strip(); }
    public synchronized void ringDevice(String v) { ringDevice = v == null ? "" : v.strip(); save(); }
    public boolean quietTest() { return System.currentTimeMillis() < quietTestUntil; }
    public long quietTestUntil() { return quietTest() ? quietTestUntil : 0; }
    /** From now for so many hours, at most 12; 0 ends it. */
    public synchronized void quietTest(int hours) {
        quietTestUntil = hours <= 0 ? 0 : System.currentTimeMillis() + Math.min(hours, 12) * 3_600_000L;
        save();
    }
    public boolean callTranscription() { return callTranscription; }
    /** "live" or "after" (see {@code transcriptionWhen}); WHATSAPPFX_STT_WHEN wins. */
    public String transcriptionWhen() { return "after".equalsIgnoreCase(pick("WHATSAPPFX_STT_WHEN", transcriptionWhen)) ? "after" : "live"; }
    /** Transcription is on and waits for the end of the call. */
    public boolean transcribeAfter() { return callTranscription && transcriptionWhen().equals("after"); }
    public synchronized void transcriptionWhen(String v) { transcriptionWhen = "after".equalsIgnoreCase(v) ? "after" : "live"; save(); }
    public String transcriptionProvider() { return "local".equalsIgnoreCase(pick("WHATSAPPFX_STT_PROVIDER", transcriptionProvider)) ? "local" : "deepgram"; }
    public boolean transcriptionEnhance() { return transcriptionEnhance; }
    public boolean transcriptionVerbatim() { return transcriptionVerbatim; }
    public boolean callAudioRecord() { return callAudioRecord; }
    public boolean callAudioKeepLocal() { return callAudioKeepLocal; }
    /** Where call recordings are filed: the attachments' folder; WHATSAPPFX_CALL_MEDIA_FOLDER (tests) puts only the recordings of calls between this app's own numbers elsewhere. */
    public java.nio.file.Path callMediaRoot() {
        var e = System.getenv("WHATSAPPFX_CALL_MEDIA_FOLDER");
        return e != null && !e.isBlank() ? java.nio.file.Path.of(e.strip()) : mediaRoot();
    }
    public String transcriptionLanguage() { return transcriptionLanguage == null || transcriptionLanguage.isBlank() ? "auto" : transcriptionLanguage.strip(); }
    public String deepgramModel() { return deepgramModel == null || deepgramModel.isBlank() ? "nova-3" : deepgramModel.strip(); }
    public String groqModel() { return groqModel == null || groqModel.isBlank() ? "whisper-large-v3" : groqModel.strip(); }
    public String transcriptionKeysFolder() { return transcriptionKeysFolder == null ? "" : transcriptionKeysFolder.strip(); }
    public synchronized void transcriptionKeysFolder(String v) { transcriptionKeysFolder = v == null ? "" : v.strip(); save(); }
    public List<String> transcriptionVocabulary() { return transcriptionVocabulary == null ? List.of() : List.copyOf(transcriptionVocabulary); }
    public synchronized void transcriptionVocabulary(List<String> v) { transcriptionVocabulary = new ArrayList<>(v); save(); }
    public boolean transcriptCorrections() { return transcriptCorrections; }
    public synchronized void transcriptCorrections(boolean v) { transcriptCorrections = v; save(); }
    public synchronized void callTranscription(boolean v) { callTranscription = v; save(); }
    public synchronized void callAudioRecord(boolean v) { callAudioRecord = v; save(); }
    /** "live" or "off"; read at start, so it takes effect when the app starts again. */
    public synchronized void calls(String v) { calls = v; save(); }
    public synchronized void transcriptionLanguage(String v) { transcriptionLanguage = v == null || v.isBlank() ? "auto" : v.strip(); save(); }
    public String transcriptionServer() { return pick("WHATSAPPFX_STT_SERVER", transcriptionServer); }
    public String transcriptionModel() { return pick("WHATSAPPFX_STT_MODEL", transcriptionModel); }
    static String pick(String env, String file) {
        var e = System.getenv(env);
        return e != null && !e.isBlank() ? e.strip() : file == null ? "" : file.strip();
    }
    public String callSpeaker() { return callSpeaker == null ? "" : callSpeaker.strip(); }
    public String callMicWav() { return pick("WHATSAPPFX_CALL_MIC_WAV", callMicWav); }
    public String callSpeakerWav() { return pick("WHATSAPPFX_CALL_SPEAKER_WAV", callSpeakerWav); }
    public synchronized void googleOtherContacts(boolean v) { googleOtherContacts = v; save(); }
    public String theme() { return "dark".equalsIgnoreCase(theme == null ? "" : theme.strip()) ? "dark" : "light"; }
    public synchronized void theme(String v) { theme = "dark".equalsIgnoreCase(v) ? "dark" : "light"; save(); }
    public int frameThickness() { return Math.max(0, Math.min(24, frameThickness)); }
    public boolean showKeys() { return showKeys; }
    public synchronized void showKeys(boolean v) { showKeys = v; save(); }
    public boolean showMemory() { return showMemory; }
    public synchronized void showMemory(boolean v) { showMemory = v; save(); }

    public String aiProvider() { return aiProvider == null ? "" : aiProvider.strip(); }
    public synchronized void aiProvider(String id) { aiProvider = id; save(); }
    /** The model chosen for this provider; blank is its default. */
    public synchronized String aiModel(String provider) { return aiModels == null ? "" : aiModels.getOrDefault(provider, "").strip(); }
    public synchronized void aiModel(String provider, String model) {
        if (aiModels == null) aiModels = new java.util.LinkedHashMap<>();
        if (model == null || model.isBlank()) aiModels.remove(provider); else aiModels.put(provider, model.strip());
        save();
    }
    public String aiAddress() { return aiAddress == null ? "" : aiAddress.strip(); }
    public synchronized void aiAddress(String v) { aiAddress = v == null ? "" : v.strip(); save(); }
    public String aiInstruction() { return aiInstruction == null ? "" : aiInstruction.strip(); }
    public synchronized void aiInstruction(String v) { aiInstruction = v == null ? "" : v.strip(); save(); }
    /** 5 to 50. */
    public int aiMessages() { return Math.clamp(aiMessages, 5, 50); }
    public synchronized void aiMessages(int n) { aiMessages = Math.clamp(n, 5, 50); save(); }
    public synchronized boolean aiAgreed(String to) { return aiAgreed != null && aiAgreed.contains(to); }
    public synchronized void aiAgreed(String to, boolean yes) {
        if (aiAgreed == null) aiAgreed = new ArrayList<>();
        aiAgreed.remove(to);
        if (yes) aiAgreed.add(to);
        save();
    }

    /** The parts of a notice: "cards", "balloons", "sounds". */
    public static final java.util.List<String> NOTIFY_PARTS = java.util.List.of("cards", "balloons", "sounds");

    public boolean notifications() { return notifications; }
    public synchronized void notifications(boolean on) { notifications = on; save(); }

    /** Is this part of the notices on for everyone (the switch over all is separate)? */
    public boolean notifyGlobal(String part) {
        return switch (part) { case "cards" -> notifyCards; case "balloons" -> notifyBalloons; case "sounds" -> notifySounds; default -> true; };
    }

    public synchronized void notifyGlobal(String part, boolean on) {
        switch (part) { case "cards" -> notifyCards = on; case "balloons" -> notifyBalloons = on; case "sounds" -> notifySounds = on; default -> { } }
        save();
    }

    private java.util.Set<String> offFor(String account) {
        var v = notifyOff == null || account == null ? null : notifyOff.get(account);
        var out = new java.util.LinkedHashSet<String>();
        if (v != null) for (var p : v.split(",")) if (!p.isBlank()) out.add(p.strip().toLowerCase(java.util.Locale.ROOT));
        return out;
    }

    /** Is this part off for this number only (the global switch is separate)? */
    public boolean notifyOffFor(String account, String part) { return offFor(account).contains(part); }

    public synchronized void notifyOffFor(String account, String part, boolean off) {
        if (account == null) return;
        var s = offFor(account);
        if (off) s.add(part); else s.remove(part);
        if (notifyOff == null) notifyOff = new java.util.LinkedHashMap<>();
        if (s.isEmpty()) notifyOff.remove(account); else notifyOff.put(account, String.join(",", s));
        save();
    }

    /** The one question the app asks: does this part of a notice show for this number right now? */
    public boolean notifyOn(String account, String part) { return notifications && notifyGlobal(part) && !notifyOffFor(account, part); }

    /** "ring", "card" or "none". */
    public String callNotice() {
        var v = callNotice == null ? "ring" : callNotice.strip().toLowerCase(java.util.Locale.ROOT);
        return v.equals("card") || v.equals("none") ? v : "ring";
    }

    public synchronized void callNotice(String v) { callNotice = v; save(); }

    /** The next of card and ring, card only, nothing. */
    public synchronized void nextCallNotice() { callNotice(switch (callNotice()) { case "ring" -> "card"; case "card" -> "none"; default -> "ring"; }); }

    public String callNoticeLabel() { return switch (callNotice()) { case "card" -> "card only"; case "none" -> "nothing"; default -> "card and ring"; }; }
}
