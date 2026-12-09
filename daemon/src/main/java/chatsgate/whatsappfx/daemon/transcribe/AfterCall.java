package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.PcmDirection;
import chatsgate.whatsappfx.wire.Paths2;

import module java.base;

/**
 * The transcript made after the call (PRP 0023), for people who want nothing on the screen during it: the call's stereo recording
 * (left this PC's microphone, right the other side) is played through the same {@link Transcriber} the live path uses, faster than
 * real time, with Groq's Whisper alone as the engine (the energy gate cuts each voice into sentences by samples, not by the clock,
 * so the text is the same as live would give) and the local engine behind it when it is set up. No second pass: it is already
 * Whisper. The transcript is saved as the live one is, under the same names.
 */
public final class AfterCall {

    static final int RATE = 16_000, CHUNK = RATE * 6 / 100, HEADER = 44;

    private AfterCall() {}

    /** Why a transcript after the call cannot be made with these settings and keys (no Groq key, no local engine), or null. */
    public static String cannotWhy(Config c) {
        if (LocalEngine.configured(c)) return null;
        if (c.transcriptionProvider().equals("local")) return "Transcription is set to the local engine, which is not set up.";
        var folder = c.transcriptionKeysFolder().isBlank() ? ApiKeys.defaultFolder() : Path.of(c.transcriptionKeysFolder());
        return ApiKeys.load("groq", folder).isEmpty() ? "No Groq key: a transcript after the call cannot be made yet. Add one in Manage keys (F9); until then calls are not transcribed." : null;
    }

    /** Groq's Whisper alone, then the local engine; with neither, no primary and a note that says what to add. */
    public static Engines engines(Config c, List<String> vocabulary) {
        Supplier<SpeechToText> local = LocalEngine.configured(c) ? () -> LocalEngine.start(c) : null;
        if (c.transcriptionProvider().equals("local"))
            return local == null ? new Engines(null, List.of(), null, "transcriptionProvider is local, but there is no local speech engine (transcriptionServer and transcriptionModel in the settings)") : new Engines(local.get(), List.of(), null, null);
        var folder = c.transcriptionKeysFolder().isBlank() ? ApiKeys.defaultFolder() : Path.of(c.transcriptionKeysFolder());
        var gk = ApiKeys.load("groq", folder);
        if (gk.isEmpty()) {
            Log.info("transcript after the call: no Groq key (" + gk.source() + ")" + (local == null ? " and no local engine" : ", using the local engine"));
            return local == null ? new Engines(null, List.of(), null, "After the call needs a Groq key (or the local engine): add one in Settings, Calls and transcription.") : new Engines(local.get(), List.of(), null, "no Groq key");
        }
        var whisper = new GroqEnhancer(GroqEnhancer.ENDPOINT, gk, c.groqModel(), c.transcriptionLanguage(), Vocabulary.groqPrompt(vocabulary));
        whisper.verbatim = c.transcriptionVerbatim();
        return new Engines(GroqStt.of(whisper), local == null ? List.of() : List.of(local), null, null);
    }

    /**
     * Transcribes the recording {@code wav} of a call and saves the transcript in the transcripts folder; the path of its .md, or null
     * when nothing could be transcribed or nothing was said (the reason is in wa.log).
     */
    public static Path run(Config config, Path wav, String contact, String callId, List<String> frequent) {
        var engines = engines(config, Vocabulary.terms(contact, config.transcriptionVocabulary(), frequent));
        return run(engines, wav, contact, callId, Paths2.home().resolve("transcripts"));
    }

    /** Takes over {@code engines} and closes them. */
    static Path run(Engines engines, Path wav, String contact, String callId, Path folder) {
        try (engines) {
            if (engines.primary() == null) {
                Log.warn("transcript after the call not made: " + engines.note());
                return null;
            }
            var t = new Transcriber(engines, contact, line -> { }, new CallClock(), new AtomicInteger());
            play(wav, callId, t);
            t.close();
            var lines = t.lines();
            if (lines.isEmpty()) {
                Log.info("call " + callId + ": nothing to transcribe after the call (" + t.state() + ")");
                return null;
            }
            var md = TranscriptFile.write(folder, TranscriptFile.stem(folder, contact), contact, callId, t.state() + ", after the call", lines); // "Transcribed by groq whisper-large-v3, after the call."
            Log.info("call transcript saved after the call: " + md.getFileName() + " (" + lines.size() + " lines)");
            return md;
        } catch (IOException | RuntimeException e) {
            Log.warn("transcript after the call not made: " + e);
            return null;
        }
    }

    /** Feeds the two voices of the WAV to the transcriber in order, on a made-up clock that runs as fast as the file is read. */
    static void play(Path wav, String callId, Transcriber t) throws IOException {
        try (var in = new BufferedInputStream(Files.newInputStream(wav), 1 << 16)) {
            var head = in.readNBytes(HEADER);
            if (head.length < HEADER || head[0] != 'R' || head[36] != 'd' || head[22] != 2 || head[34] != 16)
                throw new IOException("not a 16 kHz 16-bit stereo recording: " + wav.getFileName());
            var base = System.nanoTime();
            var at = 0L;
            while (true) {
                var raw = in.readNBytes(CHUNK * 4);
                var n = raw.length / 4;
                if (n == 0) break;
                var left = new short[n];
                var right = new short[n];
                var b = ByteBuffer.wrap(raw, 0, n * 4).order(ByteOrder.LITTLE_ENDIAN);
                for (var i = 0; i < n; i++) {
                    left[i] = b.getShort();
                    right[i] = b.getShort();
                }
                at += n;
                var nano = base + at * 1_000_000_000L / RATE;
                t.frame(callId, PcmDirection.LOCAL, left, nano);
                t.frame(callId, PcmDirection.REMOTE, right, nano);
            }
        }
    }
}
