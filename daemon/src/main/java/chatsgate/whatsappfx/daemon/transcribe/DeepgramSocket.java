package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;

import module java.base;
import module java.net.http;

/** One websocket to Deepgram: its text messages go to the assembler with the socket's start in the stream; its end is noted. */
final class DeepgramSocket implements WebSocket.Listener {

    final DeepgramAssembler assembler;
    final double baseSec;
    final Runnable onDrop;
    final StringBuilder part = new StringBuilder();
    final CompletableFuture<Void> closed = new CompletableFuture<>();
    volatile boolean closing;
    WebSocket ws;

    DeepgramSocket(DeepgramAssembler assembler, double baseSec, Runnable onDrop) {
        this.assembler = assembler;
        this.baseSec = baseSec;
        this.onDrop = onDrop;
    }

    @Override public void onOpen(WebSocket w) { w.request(1); }

    @Override
    public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
        part.append(data);
        if (last) {
            var json = part.toString();
            part.setLength(0);
            try {
                if (json.contains("\"Error\"")) Log.warn("deepgram said: " + GroqEnhancer.brief(json));
                assembler.message(json, baseSec);
            } catch (RuntimeException e) {
                Log.warn("deepgram message not understood: " + e);
            }
        }
        w.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket w, int code, String reason) {
        if (!closing) Log.warn("deepgram closed the stream: " + code + " " + reason);
        end();
        return null;
    }

    @Override
    public void onError(WebSocket w, Throwable e) {
        if (!closing) Log.warn("deepgram stream failed: " + e);
        end();
    }

    void end() {
        if (closed.complete(null) && !closing) onDrop.run();
    }

    boolean dead() { return closed.isDone(); }

    /** A send failed: this socket is done; the stream opens another. */
    void drop() {
        closed.complete(null);
        ws.abort();
    }
}
