package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.call.CallSession;
import chatsgate.whatsappfx.daemon.call.LiveCalls;
import chatsgate.whatsappfx.daemon.record.Recordings;
import chatsgate.whatsappfx.wire.Paths2;

import module java.base;

/**
 * The transcription of one call: on from the start when the setting says so (the default); the call window's key turns it off and
 * on again. Every span it was on is kept, on one clock and with line ids unique in the call, in
 * {@code <home>/transcripts/<date>-<contact>.md} (and its lines with their ids beside it as .json): written as each line becomes final,
 * so a stop in the middle of a call loses nothing said before it, and once more when the call ends. The engines come from the
 * settings and keys ({@link Engines#of}).
 */
public final class CallTranscription {

    /** Calls that were transcribed live (even for a moment): the transcript after the call (see {@link AfterCall}) is not made for them. */
    static final Set<String> LIVE = ConcurrentHashMap.newKeySet();

    static String key(String callId, String chat) { return callId + "|" + chat; }

    /** True once, when the call was transcribed live in this run; forgets it. */
    public static boolean takeLive(String callId, String chat) { return LIVE.remove(key(callId, chat)); }

    final CallSession session;
    final String contact;
    final Consumer<TranscriptLine> sink;
    final Path folder;
    final Supplier<Engines> engines;
    final CallClock clock = new CallClock();
    final AtomicInteger ids = new AtomicInteger();
    final List<TranscriptLine> kept = new ArrayList<>();
    final Set<String> used = new LinkedHashSet<>();
    final ExecutorService closer = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("stt-stop").factory());
    /** Every line final or enhanced so far, by id: written to the file as the call goes (PRP 0013). */
    final Map<String, TranscriptLine> heard = new LinkedHashMap<>();
    final AtomicBoolean writeDue = new AtomicBoolean();
    /** Told when the transcript is saved at the end, so a stop of the app waits for it. */
    final Runnable done;
    Transcriber transcriber;
    Engines current;
    boolean ended;
    String stem;
    volatile String problem;
    volatile Path saved;

    public CallTranscription(Config config, CallSession session, String contact, Consumer<TranscriptLine> sink) {
        this(config, session, contact, sink, List.of());
    }

    /** {@code frequent}: names of the chats this number talks with most; with the contact and the settings' list they become the vocabulary. */
    public CallTranscription(Config config, CallSession session, String contact, Consumer<TranscriptLine> sink, List<String> frequent) {
        this(config, session, contact, sink, Paths2.home().resolve("transcripts"),
                () -> Engines.of(config, Vocabulary.terms(contact, config.transcriptionVocabulary(), frequent)));
    }

    public CallTranscription(Config config, CallSession session, String contact, Consumer<TranscriptLine> window, Path folder, Supplier<Engines> engines) {
        this.session = session;
        this.contact = contact;
        this.sink = line -> { window.accept(line); heard(line); };
        this.folder = folder;
        this.engines = engines;
        this.done = session.phase().live() ? LiveCalls.finishing("transcript of " + session.callId()) : () -> { };
        session.onChange(s -> { if (s.phase() == CallPhase.ENDED) end(); });
        if (config.callTranscription() && !config.transcriptionWhen().equals("after")) start();
    }

    /** A line came: once it is final (or enhanced) the file on disk is brought up to date, off the engines' threads. */
    void heard(TranscriptLine line) {
        if (line.partial()) return;
        synchronized (heard) { heard.put(line.id(), line.copy()); }
        if (!writeDue.compareAndSet(false, true)) return;
        try {
            closer.execute(this::writeNow);
        } catch (RejectedExecutionException e) {
            writeDue.set(false);
        }
    }

    void writeNow() {
        writeDue.set(false);
        var lines = merged();
        if (lines.isEmpty()) return;
        try {
            var first = stem == null;
            var md = TranscriptFile.write(folder, stem(), contact, session.callId(), engines(), lines);
            if (first) Log.info("call " + session.callId() + ": transcript written as the call goes, " + md.getFileName());
        } catch (IOException e) {
            Log.warn("call transcript not written yet: " + e.getMessage());
        }
    }

    /** One name for the whole call, chosen at its first line. */
    synchronized String stem() {
        if (stem == null) stem = TranscriptFile.stem(folder, contact);
        return stem;
    }

    String engines() {
        var all = new LinkedHashSet<>(used);
        var now = state();
        if (now != null) all.add(now);
        return String.join("; ", all);
    }

    /** The lines heard so far and those of the spans already closed, one per id, in the order spoken. */
    List<TranscriptLine> merged() {
        var byId = new LinkedHashMap<String, TranscriptLine>();
        synchronized (heard) { byId.putAll(heard); }
        synchronized (kept) { for (var l : kept) byId.put(l.id(), l); }
        return byId.values().stream().sorted(Comparator.comparingDouble(TranscriptLine::start)).toList();
    }

    public synchronized boolean on() { return transcriber != null; }
    public String problem() { return problem; }
    public Path saved() { return saved; }

    /** What transcribes now, for the indicator; null when off. */
    public synchronized String state() { return transcriber == null ? null : transcriber.state(); }

    /** On to off keeps what was heard for the file at the end; off to on goes on with the same clock and ids. */
    public synchronized void toggle() { if (on()) stop(); else start(); }

    /** Starts with the engines of the settings; when there is none, {@link #problem} says what is missing. */
    public synchronized void start() {
        if (on() || ended || session.phase() == CallPhase.ENDED) return;
        problem = null;
        var e = engines.get();
        if (e.primary() == null) {
            problem = Engines.NO_KEY.equals(e.note()) ? e.note() : "Transcription needs a speech service or engine: " + e.note();
            Log.warn("call transcription unavailable: " + e.note());
            return;
        }
        begin(e);
    }

    /** Starts with these engines; tests give stand-ins. */
    public synchronized void begin(Engines e) {
        if (on() || ended) return;
        current = e;
        LIVE.add(key(session.callId(), session.chat()));
        transcriber = new Transcriber(e, contact, sink, clock, ids);
        session.addTap(transcriber);
        Log.info("call " + session.callId() + ": transcribing, " + transcriber.state());
    }

    public void begin(SpeechToText stt) { begin(Engines.just(stt)); }

    /** Stops listening for now; the words in flight and the second passes finish, and the lines wait for the end of the call. */
    public void stop() { close(false); }

    /** The call ended: the last span closes and everything transcribed in the call is saved. */
    void end() { close(true); }

    synchronized void close(boolean callEnded) {
        Transcriber t;
        Engines e;
        synchronized (this) {
            if (ended) return;
            ended = callEnded;
            t = transcriber;
            e = current;
            transcriber = null;
            current = null;
        }
        if (t != null) session.removeTap(t);
        closer.execute(() -> {
            if (t != null) {
                used.add(t.state());
                t.close();
                e.close();
                synchronized (kept) { kept.addAll(t.lines()); }
            }
            if (callEnded) save();
        });
        if (callEnded) closer.shutdown();
    }

    /** The end of the call: the engines' own final lines, written over what was written as the call went, under the same name. */
    void save() {
        try {
            List<TranscriptLine> lines;
            synchronized (kept) { lines = kept.stream().sorted(Comparator.comparingDouble(TranscriptLine::start)).toList(); }
            if (lines.isEmpty()) lines = merged();
            if (lines.isEmpty()) return;
            saved = TranscriptFile.write(folder, stem(), contact, session.callId(), String.join("; ", used), lines);
            Log.info("call transcript saved: " + saved.getFileName() + " (" + lines.size() + " lines)");
            Recordings.transcriptSaved(Recordings.folder(), session.callId(), session.chat(), saved);
        } catch (IOException ex) {
            Log.warn("call transcript not saved: " + ex);
        } finally {
            done.run();
        }
    }
}
