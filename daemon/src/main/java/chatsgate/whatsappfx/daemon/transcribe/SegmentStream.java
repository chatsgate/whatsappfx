package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;

import module java.base;

/** One voice of {@link SegmentingStt}: the energy gate, and the decoding on a worker thread so the tap never waits. */
final class SegmentStream implements SpeechToText.Stream {

    static final int RATE = SegmentingStt.RATE;
    static final int PREROLL = RATE / 5, HANGOVER = RATE * 7 / 10, MIN_SPEECH = RATE * 3 / 10, MAX_UTT = RATE * 25, PARTIAL_EVERY = RATE * 12 / 10;
    static final int GIVE_UP_AFTER = 2;

    final SegmentingStt stt;
    final SpeechToText.Listener out;
    final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("stt-decode").daemon().factory());
    final AtomicInteger pending = new AtomicInteger(), epoch = new AtomicInteger(), failures = new AtomicInteger();
    final ArrayDeque<short[]> preroll = new ArrayDeque<>();
    volatile boolean gaveUp;
    int prerollLen;
    short[] buf = new short[RATE * 30];
    int len, silent, speech;
    long fed, startAbs, lastPartialAt;
    boolean inUtt;
    double floor = 150;

    SegmentStream(SegmentingStt stt, SpeechToText.Listener out) {
        this.stt = stt;
        this.out = out;
    }

    @Override
    public void accept(short[] pcm) {
        if (gaveUp) return;
        var rms = SegmentingStt.rms(pcm);
        var loud = rms > Math.max(350, floor * 3);
        if (!loud && !inUtt) floor = floor * 0.95 + rms * 0.05;
        if (!inUtt) {
            if (!loud) {
                preroll.add(pcm);
                prerollLen += pcm.length;
                while (prerollLen > PREROLL) prerollLen -= preroll.poll().length;
                fed += pcm.length;
                return;
            }
            inUtt = true;
            len = 0;
            silent = 0;
            speech = 0;
            for (var p : preroll) append(p);
            startAbs = fed - prerollLen;
            preroll.clear();
            prerollLen = 0;
            lastPartialAt = fed;
        }
        append(pcm);
        fed += pcm.length;
        if (loud) { speech += pcm.length; silent = 0; } else silent += pcm.length;
        if (silent >= HANGOVER || len >= MAX_UTT) { finish(); return; }
        if (stt.partials && fed - lastPartialAt >= PARTIAL_EVERY && pending.get() == 0 && speech >= MIN_SPEECH) {
            lastPartialAt = fed;
            submit(Arrays.copyOf(buf, len), startAbs, fed, true);
        }
    }

    void finish() {
        if (!inUtt) return;
        inUtt = false;
        epoch.incrementAndGet();
        if (speech >= MIN_SPEECH) submit(Arrays.copyOf(buf, len), startAbs, startAbs + len - silent, false);
        len = 0;
    }

    void append(short[] p) {
        if (len + p.length > buf.length) buf = Arrays.copyOf(buf, Math.max(buf.length * 2, len + p.length));
        System.arraycopy(p, 0, buf, len, p.length);
        len += p.length;
    }

    void submit(short[] pcm, long start, long end, boolean partial) {
        var ep = epoch.get();
        if (partial) pending.incrementAndGet();
        try {
            worker.submit(() -> decode(pcm, start, end, partial, ep));
        } catch (RejectedExecutionException e) {
            if (partial) pending.decrementAndGet();
        }
    }

    void decode(short[] pcm, long start, long end, boolean partial, int ep) {
        if (gaveUp) return;
        try {
            var f = new float[pcm.length];
            for (var i = 0; i < f.length; i++) f[i] = pcm[i] / 32768f;
            var text = stt.decoder.get(10, TimeUnit.MINUTES).decode(f).strip();
            failures.set(0);
            if (text.isEmpty()) return;
            if (!partial) out.fin(text, start / (double) RATE, end / (double) RATE);
            else if (ep == epoch.get()) out.partial(text, start / (double) RATE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            var why = e instanceof ExecutionException x && x.getCause() != null ? x.getCause() : e;
            Log.warn(stt.name() + " could not transcribe: " + why.getMessage());
            if (failures.incrementAndGet() >= GIVE_UP_AFTER && !gaveUp) {
                gaveUp = true;
                out.failed(why.getMessage() == null ? why.getClass().getSimpleName() : why.getMessage());
            }
        } finally {
            if (partial) pending.decrementAndGet();
        }
    }

    @Override
    public void close() {
        finish();
        worker.shutdown();
        try { worker.awaitTermination(2, TimeUnit.MINUTES); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
