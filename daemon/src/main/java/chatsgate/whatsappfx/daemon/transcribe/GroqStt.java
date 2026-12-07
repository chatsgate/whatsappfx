package chatsgate.whatsappfx.daemon.transcribe;

import java.util.concurrent.CompletableFuture;

/** Groq's Whisper alone as the live engine: each sentence (cut by the energy gate) is one request; no partial text in between. */
final class GroqStt {

    private GroqStt() {}

    static SpeechToText of(GroqEnhancer whisper) {
        Decoder d = samples -> {
            var pcm = new short[samples.length];
            for (var i = 0; i < pcm.length; i++) pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(samples[i] * 32768f)));
            return whisper.transcribe(pcm);
        };
        return new SegmentingStt(CompletableFuture.completedFuture(d), () -> {}, whisper.name(), false);
    }
}
