package chatsgate.whatsappfx.core.ai;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import module java.base;
import module java.net.http;

/**
 * One request to a provider, on a thread of its own, with a whole-request limit of 60 seconds. It is made by a person's press only
 * and never repeated by itself. {@link #stop} ends the request and lets go of whoever waited for it, so a closed window is not held.
 */
public final class AiCall {

    public static final Duration LIMIT = Duration.ofSeconds(60);

    final AiTarget target;
    final Duration limit;
    /** Told once, off the FX thread: the text and null, or null and the reason. Taken away by {@link #stop}. */
    private final AtomicReference<BiConsumer<String, String>> then;
    private volatile Thread thread;

    private AiCall(AiTarget target, Duration limit, BiConsumer<String, String> then) {
        this.target = target;
        this.limit = limit;
        this.then = new AtomicReference<>(then);
    }

    /** Asks for a text with the key kept for the target's provider. Returns at once. */
    public static AiCall start(AiTarget target, String system, String user, BiConsumer<String, String> then) {
        return start(target, () -> AiKeys.open(target.provider()), LIMIT, system, user, then);
    }

    /** The smallest request there is, to see whether the key and the model work; nothing of any chat goes with it. */
    public static AiCall test(AiTarget target, BiConsumer<String, String> then) {
        return start(target, "You are being tested. Answer with the one word OK.", "Say OK.", then);
    }

    static AiCall start(AiTarget target, Supplier<String> key, Duration limit, String system, String user, BiConsumer<String, String> then) {
        var c = new AiCall(target, limit, then);
        c.thread = Thread.ofVirtual().name("wa-ai").unstarted(() -> c.run(key, system, user));
        c.thread.start();
        return c;
    }

    /** Ends it: nobody is told anything any more, and the connection is closed. */
    public void stop() {
        if (then.getAndSet(null) != null) thread.interrupt();
    }

    private void run(Supplier<String> key, String system, String user) {
        String text = null, problem = null;
        try {
            text = ask(key.get(), system, user);
        } catch (AiProblem e) {
            problem = e.getMessage();
        } catch (InterruptedException e) {
            return;
        } catch (RuntimeException e) {
            // its message may quote a header, and with it the key
            problem = "The request to " + target.label() + " could not be made (" + e.getClass().getSimpleName() + ").";
        }
        var tell = then.getAndSet(null);
        if (tell == null) return;
        if (problem != null) Log.warn("AI reply, " + target.provider().id + ": " + problem);
        tell.accept(text, problem);
    }

    private String ask(String key, String system, String user) throws AiProblem, InterruptedException {
        var bad = target.problem();
        if (bad != null) throw new AiProblem(bad);
        if (key == null) throw new AiProblem("There is no key for " + target.label() + " that can be used. Enter it in Settings, AI replies.");
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).version("http".equals(target.endpoint().getScheme()) ? HttpClient.Version.HTTP_1_1 : HttpClient.Version.HTTP_2).build();
        try {
            var r = http.sendAsync(request(key, system, user), HttpResponse.BodyHandlers.ofString()).get(limit.toMillis(), TimeUnit.MILLISECONDS);
            if (r.statusCode() / 100 != 2) throw AiAnswer.refused(target, r.statusCode(), r.body());
            return AiAnswer.text(target, r.body());
        } catch (TimeoutException e) {
            throw new AiProblem(target.label() + " took longer than " + limit.toSeconds() + " seconds, so the request was ended. Try again, or a faster model.");
        } catch (ExecutionException e) {
            throw new AiProblem("No connection to " + target.label() + ". Check the internet connection and try again.");
        } finally {
            http.shutdownNow();
        }
    }

    HttpRequest request(String key, String system, String user) {
        var anthropic = target.provider() == AiProvider.ANTHROPIC;
        var messages = new JsonArray();
        var body = new JsonObject();
        body.addProperty("model", target.model());
        if (anthropic) {
            body.addProperty("max_tokens", 16000); // the model's thinking counts too
            body.addProperty("system", system);
        } else messages.add(message("system", system));
        messages.add(message("user", user));
        body.add("messages", messages);
        var r = HttpRequest.newBuilder(target.endpoint()).header("Content-Type", "application/json");
        if (anthropic) r.header("x-api-key", key).header("anthropic-version", "2026-10-21");
        else r.header("Authorization", "Bearer " + key);
        return r.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
    }

    private static JsonObject message(String role, String content) {
        var m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }
}
