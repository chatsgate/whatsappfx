package chatsgate.whatsappfx.daemon.transcribe;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

/** One stream of {@link ScriptedStt}. */
final class ScriptedStream implements SpeechToText.Stream {

    final AtomicLong count;
    final BiConsumer<Long, SpeechToText.Listener> script;
    final SpeechToText.Listener out;

    ScriptedStream(AtomicLong count, BiConsumer<Long, SpeechToText.Listener> script, SpeechToText.Listener out) {
        this.count = count;
        this.script = script;
        this.out = out;
    }

    @Override public void accept(short[] pcm) { script.accept(count.addAndGet(pcm.length), out); }

    @Override public void close() {}
}
