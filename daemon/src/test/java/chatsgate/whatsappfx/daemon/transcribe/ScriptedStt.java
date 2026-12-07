package chatsgate.whatsappfx.daemon.transcribe;

import module java.base;

/**
 * A stand-in engine: each opened stream (in open order) runs its script on every piece of audio with the samples it has had so
 * far, and reports what the script says. {@link #at} makes a step that fires once when enough audio has come.
 */
final class ScriptedStt implements SpeechToText {

    final String name;
    final List<BiConsumer<Long, Listener>> scripts;
    final List<AtomicLong> received = new CopyOnWriteArrayList<>();
    final AtomicInteger opened = new AtomicInteger();

    @SafeVarargs
    ScriptedStt(String name, BiConsumer<Long, Listener>... scripts) {
        this.name = name;
        this.scripts = List.of(scripts);
    }

    static BiConsumer<Long, Listener> at(double seconds, Consumer<Listener> step) {
        var done = new AtomicBoolean();
        return (n, l) -> { if (n >= seconds * 16000 && done.compareAndSet(false, true)) step.accept(l); };
    }

    @SafeVarargs
    static BiConsumer<Long, Listener> steps(BiConsumer<Long, Listener>... all) {
        return (n, l) -> { for (var s : all) s.accept(n, l); };
    }

    @Override public String name() { return name; }

    @Override
    public Stream open(Listener l) {
        var i = opened.getAndIncrement();
        var script = i < scripts.size() ? scripts.get(i) : (BiConsumer<Long, Listener>) (n, x) -> {};
        var count = new AtomicLong();
        received.add(count);
        return new ScriptedStream(count, script, l);
    }

    @Override public void close() {}
}
