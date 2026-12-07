package chatsgate.whatsappfx.daemon.transcribe;

import io.javalin.Javalin;

import module java.base;

/**
 * A stand-in for Groq's {@code /openai/v1/audio/transcriptions} on 127.0.0.1. By key: "bad" 401, "busy" 429 (Retry-After
 * {@link #retryAfter}), "boom" 400, anything else 200 with verbose JSON whose text is {@link #reply} applied to the WAV's sample
 * count. Records each request's fields and file.
 */
final class FakeGroq implements AutoCloseable {

    final Javalin app;
    final List<String> auths = new CopyOnWriteArrayList<>();
    final List<Map<String, List<String>>> fields = new CopyOnWriteArrayList<>();
    final List<byte[]> files = new CopyOnWriteArrayList<>();
    volatile Function<Integer, String> reply = n -> "The blue lantern is on the table.";
    volatile String retryAfter = "1";

    FakeGroq() {
        app = Javalin.create(cfg -> cfg.showJavalinBanner = false);
        app.post("/openai/v1/audio/transcriptions", ctx -> {
            var key = String.valueOf(ctx.header("Authorization")).replaceFirst("^Bearer ", "");
            auths.add(key);
            fields.add(ctx.formParamMap());
            var file = ctx.uploadedFile("file");
            var bytes = file == null ? new byte[0] : file.content().readAllBytes();
            files.add(bytes);
            switch (key) {
                case "bad" -> ctx.status(401).result("{\"error\":{\"message\":\"Invalid API Key\"}}");
                case "busy" -> ctx.status(429).header("retry-after", retryAfter).result("{\"error\":{\"message\":\"rate limit\"}}");
                case "boom" -> ctx.status(400).result("{\"error\":{\"message\":\"bad audio\"}}");
                default -> ctx.contentType("application/json").result("{\"text\":\" " + reply.apply(Math.max(0, bytes.length - 44) / 2)
                        + "\",\"segments\":[{\"id\":0,\"start\":0.0,\"end\":1.0,\"no_speech_prob\":0.01}],\"words\":[{\"word\":\"The\",\"start\":0.1,\"end\":0.3}]}");
            }
        });
        app.start("127.0.0.1", 0);
    }

    URI uri() { return URI.create("http://127.0.0.1:" + app.port() + "/openai/v1/audio/transcriptions"); }

    @Override public void close() { app.stop(); }
}
