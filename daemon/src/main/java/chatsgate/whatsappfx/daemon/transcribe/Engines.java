package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Log;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The engines of one call's transcription: the live one, the ones to go on with when it fails, in order (each started only when
 * first needed, once for both voices), the optional second pass, and a note on why it is not the usual setup. {@link #of(Config)}
 * reads the settings and the keys.
 */
public final class Engines implements AutoCloseable {

    final SpeechToText primary;
    final List<Supplier<SpeechToText>> fallbacks;
    final SpeechToText[] started;
    final GroqEnhancer enhancer;
    final String note;

    public Engines(SpeechToText primary, List<Supplier<SpeechToText>> fallbacks, GroqEnhancer enhancer, String note) {
        this.primary = primary;
        this.fallbacks = List.copyOf(fallbacks);
        this.started = new SpeechToText[fallbacks.size()];
        this.enhancer = enhancer;
        this.note = note;
    }

    /** What the call window says when there is nothing to transcribe with (recording does not depend on it). */
    public static final String NO_KEY = "No transcription: add a Deepgram or Groq key in Settings, Calls and transcription.";

    public static Engines just(SpeechToText stt) { return new Engines(stt, List.of(), null, null); }

    /**
     * From the settings. "deepgram" (the default): Deepgram live, Groq's Whisper on each finished sentence; when Deepgram fails,
     * Groq's Whisper alone (sentence by sentence, no partial text), and only when that fails too, the local engine (experimental,
     * a heavy load on the PC). Without a Deepgram key Groq alone is the live one. "local": only the engine on this PC. A null
     * primary means nothing can transcribe; {@link #note} says why.
     */
    public static Engines of(Config c) {
        return of(c, List.of());
    }

    /** As {@link #of(Config)}, with the names to spell right ({@link Vocabulary#terms}) for both services. */
    public static Engines of(Config c, List<String> vocabulary) {
        Supplier<SpeechToText> local = LocalEngine.configured(c) ? () -> LocalEngine.start(c) : null;
        var noLocal = "no local speech engine either (transcriptionServer and transcriptionModel in the settings)";
        if (c.transcriptionProvider().equals("local"))
            return local == null ? new Engines(null, List.of(), null, "transcriptionProvider is local, but " + noLocal) : new Engines(local.get(), List.of(), null, null);
        var folder = c.transcriptionKeysFolder().isBlank() ? ApiKeys.defaultFolder() : Path.of(c.transcriptionKeysFolder());
        var dk = ApiKeys.load("deepgram", folder);
        var gk = ApiKeys.load("groq", folder);
        var whisper = gk.isEmpty() ? null : new GroqEnhancer(GroqEnhancer.ENDPOINT, gk, c.groqModel(), c.transcriptionLanguage(), Vocabulary.groqPrompt(vocabulary));
        if (whisper != null) whisper.verbatim = c.transcriptionVerbatim();
        Supplier<SpeechToText> groqAlone = whisper == null ? null : () -> GroqStt.of(whisper);
        var after = new ArrayList<Supplier<SpeechToText>>();
        if (groqAlone != null) after.add(groqAlone);
        if (local != null) after.add(local);
        if (!dk.isEmpty())
            return new Engines(new DeepgramStt(DeepgramStt.ENDPOINT, dk, c.deepgramModel(), c.transcriptionLanguage(), Vocabulary.keyterms(vocabulary)), after, c.transcriptionEnhance() ? whisper : null, null);
        var why = "no Deepgram key (" + dk.source() + ")";
        if (groqAlone != null) return new Engines(groqAlone.get(), local == null ? List.of() : List.of(local), null, why);
        // the friendly answer the call window shows; the details go to wa.log
        if (local == null) Log.info("call transcription: " + why + ", no Groq key (" + gk.source() + ") and " + noLocal);
        return local == null ? new Engines(null, List.of(), null, NO_KEY) : new Engines(local.get(), List.of(), null, why);
    }

    public SpeechToText primary() { return primary; }
    public GroqEnhancer enhancer() { return enhancer; }
    public String note() { return note; }

    /** The {@code level}-th engine to go on with (0 first), started at its first need; null when there is none. */
    public synchronized SpeechToText fallback(int level) {
        if (level >= started.length) return null;
        if (started[level] == null) started[level] = fallbacks.get(level).get();
        return started[level];
    }

    /** Why an engine in use cannot work, or null. */
    public synchronized String problem() {
        for (var i = started.length - 1; i >= 0; i--) if (started[i] != null && started[i].problem() != null) return started[i].problem();
        return primary == null ? null : primary.problem();
    }

    @Override
    public synchronized void close() {
        if (primary != null) primary.close();
        for (var s : started) if (s != null) s.close();
    }
}
