package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Log;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/** The speech engine on this PC: the sherpa-onnx server of the settings, started in the background, under {@link SegmentingStt}. */
final class LocalEngine {

    private LocalEngine() {}

    static boolean configured(Config c) { return !c.transcriptionServer().isBlank() && !c.transcriptionModel().isBlank(); }

    /** Returns at once; audio heard while the model loads waits for it. Closing stops the server, also one still starting. */
    static SpeechToText start(Config c) {
        var decoder = new CompletableFuture<Decoder>();
        Thread.ofVirtual().name("stt-start").start(() -> {
            try {
                decoder.complete(SherpaServer.start(Path.of(c.transcriptionServer()), Path.of(c.transcriptionModel()), 2));
            } catch (Exception e) {
                Log.warn("local speech engine did not start: " + e.getMessage());
                decoder.completeExceptionally(e);
            }
        });
        return new SegmentingStt(decoder, () -> decoder.thenAccept(d -> { if (d instanceof SherpaServer s) s.close(); }), "local engine (experimental)", true);
    }
}
