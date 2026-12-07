package chatsgate.whatsappfx.daemon.transcribe;

/**
 * Streaming speech to text, one {@link Stream} per voice. Results come on any thread, in order within a stream. Times are seconds
 * from the stream's first sample.
 */
public interface SpeechToText extends AutoCloseable {

    Stream open(Listener listener);

    /** What the saved transcript and the window call it, e.g. "deepgram nova-3" or "local". */
    default String name() { return "local"; }

    /** Why the engine cannot work (it did not start, ...), or null. */
    default String problem() { return null; }

    @Override void close();

    interface Listener {
        /** The utterance so far, from {@code startSec}; replaced by the next partial or by the final. */
        void partial(String text, double startSec);

        /** The utterance is finished. */
        void fin(String text, double startSec, double endSec);

        /** The engine gave up on this stream (no key accepted, offline, the service failed): no more results will come. */
        default void failed(String reason) {}
    }

    interface Stream extends AutoCloseable {
        /** 16 kHz mono 16-bit samples, any length. Never blocks on the engine. */
        void accept(short[] pcm);

        /** Flushes the utterance being spoken and waits for the engine to finish what is queued. */
        @Override void close();
    }
}
