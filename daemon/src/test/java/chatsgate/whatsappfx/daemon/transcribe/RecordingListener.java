package chatsgate.whatsappfx.daemon.transcribe;

import module java.base;

/** Writes down what an engine stream reported, as "partial|text|start", "fin|text|start|end", "failed|reason" (times to 2 decimals). */
final class RecordingListener implements SpeechToText.Listener {

    final List<String> events = new CopyOnWriteArrayList<>();

    @Override public void partial(String text, double startSec) { events.add(String.format(Locale.ROOT, "partial|%s|%.2f", text, startSec)); }

    @Override public void fin(String text, double startSec, double endSec) { events.add(String.format(Locale.ROOT, "fin|%s|%.2f|%.2f", text, startSec, endSec)); }

    @Override public void failed(String reason) { events.add("failed|" + reason); }

    boolean waitFor(Predicate<List<String>> p, long ms) throws InterruptedException {
        for (var until = System.currentTimeMillis() + ms; System.currentTimeMillis() < until; Thread.sleep(20)) if (p.test(events)) return true;
        return p.test(events);
    }
}
