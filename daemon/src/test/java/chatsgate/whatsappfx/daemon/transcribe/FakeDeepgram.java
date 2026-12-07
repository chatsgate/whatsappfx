package chatsgate.whatsappfx.daemon.transcribe;

import io.javalin.Javalin;
import io.javalin.http.UnauthorizedResponse;
import io.javalin.websocket.WsContext;

import module java.base;

/**
 * A stand-in for Deepgram's streaming endpoint on 127.0.0.1: refuses keys not in {@code good} with 401, counts the audio of each
 * connection, and runs a script that answers with Results JSON as audio arrives (and on CloseStream).
 */
final class FakeDeepgram implements AutoCloseable {

    final Javalin app;
    final Set<String> good;
    final List<String> auths = new CopyOnWriteArrayList<>(), queries = new CopyOnWriteArrayList<>(), controls = new CopyOnWriteArrayList<>();
    final Map<Integer, Long> samples = new ConcurrentHashMap<>();
    final AtomicInteger connections = new AtomicInteger();
    volatile FakeDeepgramScript script = (c, s, ctl, ctx) -> {};

    FakeDeepgram(Set<String> good) {
        this.good = good;
        app = Javalin.create(cfg -> cfg.showJavalinBanner = false);
        app.wsBeforeUpgrade("/v1/listen", ctx -> {
            var auth = ctx.header("Authorization");
            auths.add(auth == null ? "" : auth);
            if (auth == null || !good.contains(auth.replaceFirst("^Token ", ""))) throw new UnauthorizedResponse();
        });
        app.ws("/v1/listen", ws -> {
            ws.onConnect(ctx -> {
                ctx.attribute("conn", connections.incrementAndGet());
                queries.add(ctx.queryString());
            });
            ws.onBinaryMessage(ctx -> {
                int conn = ctx.attribute("conn");
                var n = samples.merge(conn, (long) ctx.length() / 2, Long::sum);
                script.on(conn, n, null, ctx);
            });
            ws.onMessage(ctx -> {
                int conn = ctx.attribute("conn");
                controls.add(ctx.message());
                script.on(conn, samples.getOrDefault(conn, 0L), ctx.message(), ctx);
            });
        });
        app.start("127.0.0.1", 0);
    }

    URI uri() { return URI.create("ws://127.0.0.1:" + app.port() + "/v1/listen"); }

    long samples(int conn) { return samples.getOrDefault(conn, 0L); }

    /** A Results message; words as alternating "text", start, end. */
    static String results(boolean isFinal, boolean speechFinal, double start, double duration, Object... words) {
        var w = new StringJoiner(",");
        var t = new StringJoiner(" ");
        for (var i = 0; i < words.length; i += 3) {
            w.add("{\"word\":\"" + words[i] + "\",\"start\":" + words[i + 1] + ",\"end\":" + words[i + 2] + "}");
            t.add((String) words[i]);
        }
        return "{\"type\":\"Results\",\"is_final\":" + isFinal + ",\"speech_final\":" + speechFinal + ",\"start\":" + start + ",\"duration\":" + duration
                + ",\"channel\":{\"alternatives\":[{\"transcript\":\"" + t + "\",\"words\":[" + w + "]}]}}";
    }

    @Override public void close() { app.stop(); }
}
