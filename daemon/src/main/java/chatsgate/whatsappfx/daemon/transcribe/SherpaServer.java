package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.JsonParser;

import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

/**
 * A local sherpa-onnx offline websocket server (a separate program, started on a free loopback port for the length of a call) loaded
 * with one transducer model. Each utterance goes over a short websocket on 127.0.0.1 and one JSON answer comes back. Nothing leaves the PC.
 */
public final class SherpaServer implements Decoder, AutoCloseable {

    final Process proc;
    final int port;
    final HttpClient http = HttpClient.newHttpClient();

    private SherpaServer(Process proc, int port) { this.proc = proc; this.port = port; }

    /** Starts the program and waits until it listens (the model load; seconds). Throws with a plain reason when it cannot. */
    public static SherpaServer start(Path exe, Path modelDir, int threads) throws Exception {
        if (!Files.isRegularFile(exe)) throw new IllegalStateException("speech server program not found: " + exe);
        for (var f : List.of("encoder", "decoder", "joiner"))
            find(modelDir, f);
        int port;
        try (var s = new ServerSocket(0)) { port = s.getLocalPort(); }
        var pb = new ProcessBuilder(exe.toString(), "--port=" + port, "--num-work-threads=" + threads, "--tokens=" + modelDir.resolve("tokens.txt"),
                "--encoder=" + find(modelDir, "encoder"), "--decoder=" + find(modelDir, "decoder"), "--joiner=" + find(modelDir, "joiner"), "--max-batch-size=1");
        pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        pb.directory(exe.getParent().toFile());
        var p = pb.start();
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
        while (System.nanoTime() < deadline) {
            if (!p.isAlive()) throw new IllegalStateException("the speech server stopped at start (exit " + p.exitValue() + "); is the model folder right: " + modelDir);
            try (var s = new Socket("127.0.0.1", port)) { return new SherpaServer(p, port); } catch (java.io.IOException e) { Thread.sleep(150); }
        }
        p.destroyForcibly();
        throw new IllegalStateException("the speech server did not start in 90 seconds");
    }

    static Path find(Path dir, String prefix) throws java.io.IOException {
        try (var s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().startsWith(prefix) && p.toString().endsWith(".onnx")).sorted((a, b) -> a.toString().contains("int8") ? -1 : 1).findFirst()
                    .orElseThrow(() -> new IllegalStateException(prefix + "*.onnx missing in " + dir));
        }
    }

    @Override
    public String decode(float[] samples) throws Exception {
        var buf = ByteBuffer.allocate(8 + samples.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(16000).putInt(samples.length * 4);
        for (var f : samples) buf.putFloat(f);
        buf.flip();
        var answer = new CompletableFuture<String>();
        var ws = http.newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + port), new WebSocket.Listener() {
            final StringBuilder text = new StringBuilder();
            @Override public void onOpen(WebSocket w) { w.request(1); }
            @Override public CompletionStage<?> onText(WebSocket w, CharSequence d, boolean last) {
                text.append(d);
                if (last) answer.complete(text.toString());
                w.request(1);
                return null;
            }
            @Override public void onError(WebSocket w, Throwable e) { answer.completeExceptionally(e); }
            @Override public CompletionStage<?> onClose(WebSocket w, int c, String r) { answer.completeExceptionally(new java.io.IOException("closed before an answer")); return null; }
        }).get(10, TimeUnit.SECONDS);
        try {
            ws.sendBinary(buf, true).get(30, TimeUnit.SECONDS);
            var json = answer.get(120, TimeUnit.SECONDS);
            var o = JsonParser.parseString(json).getAsJsonObject();
            return o.has("text") ? o.get("text").getAsString() : "";
        } finally {
            try { ws.sendText("Done", true).get(2, TimeUnit.SECONDS); } catch (Exception ignored) { }
            ws.abort();
        }
    }

    @Override
    public void close() {
        proc.destroy();
        try { if (!proc.waitFor(3, TimeUnit.SECONDS)) proc.destroyForcibly(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        Log.info("speech server stopped");
    }
}
