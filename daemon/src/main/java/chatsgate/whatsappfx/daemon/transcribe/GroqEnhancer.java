package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import module java.base;
import module java.net.http;

/**
 * The second pass: one finished utterance, cut from the voice's ring with a little padding, sent as a WAV to Groq's Whisper
 * (OpenAI-style {@code /audio/transcriptions}, verbose JSON with word and segment times). The answer replaces the live text when
 * it is plausible; any failure keeps the live text. Keys rotate on 429 (Retry-After) and are dropped on 401/403.
 */
public final class GroqEnhancer {

    public static final URI ENDPOINT = URI.create("https://api.groq.com/openai/v1/audio/transcriptions");

    final URI endpoint;
    final ApiKeys keys;
    final String model, language;
    /** Whisper's prompt: the names to spell right ({@link Vocabulary#groqPrompt}), or null. */
    final String prompt;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    volatile String problem;
    /** The setting {@code transcriptionVerbatim}: the second pass may not reword the live text. */
    volatile boolean verbatim = true;

    public GroqEnhancer(URI endpoint, ApiKeys keys, String model, String language) {
        this(endpoint, keys, model, language, null);
    }

    /** {@code language}: blank or "auto" lets Whisper detect it; else an ISO-639-1 code (a longer tag is cut to its first part). */
    public GroqEnhancer(URI endpoint, ApiKeys keys, String model, String language, String prompt) {
        this.endpoint = endpoint;
        this.prompt = prompt;
        this.keys = keys;
        this.model = model;
        var l = language == null ? "" : language.strip().toLowerCase(Locale.ROOT);
        this.language = l.isEmpty() || l.equals("auto") || l.equals("multi") ? "" : l.split("[-_]")[0];
    }

    public String name() { return "groq " + model; }

    /** The last failure, null after a success. */
    public String problem() { return problem; }

    /** The better text, or null to keep {@code live} (Groq failed, heard nothing, or answered implausibly). Blocking; seconds at most. */
    public String enhance(short[] pcm, String live) throws InterruptedException {
        try {
            var text = transcribe(pcm);
            return text.isEmpty() || words(text) > 3 * words(live) + 6 ? null : text;
        } catch (IOException e) {
            return null;
        }
    }

    /** Whisper's text of the audio, "" when it heard no speech. Throws with the reason when Groq cannot answer. Blocking. */
    public String transcribe(short[] pcm) throws IOException, InterruptedException {
        for (var attempt = 0; attempt < keys.size() + 2; attempt++) {
            var key = keys.pick();
            if (key == null) throw fail("no Groq key left (all refused)");
            var wait = keys.restFor(key);
            if (wait > 10_000) throw fail("Groq is throttling every key");
            if (wait > 0) Thread.sleep(wait);
            HttpResponse<String> r;
            try {
                r = http.send(request(key, pcm), HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                throw fail("Groq unreachable: " + e.getClass().getSimpleName());
            }
            switch (r.statusCode()) {
                case 200 -> { problem = null; return heard(r.body()); }
                case 401, 403 -> keys.refuse(key);
                case 429 -> keys.rest(key, retryAfterMs(r));
                case 500, 502, 503, 504 -> Thread.sleep(800);
                default -> throw fail("Groq answered " + r.statusCode() + ": " + brief(r.body()));
            }
        }
        throw fail("Groq gave no answer after retries");
    }

    IOException fail(String why) {
        if (!why.equals(problem)) Log.warn("call transcription, Groq: " + why);
        problem = why;
        return new IOException(why);
    }

    HttpRequest request(String key, short[] pcm) {
        var boundary = "----wafx" + Long.toHexString(new Random().nextLong());
        var body = form(boundary, pcm);
        return HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(30)).header("Authorization", "Bearer " + key)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary).POST(HttpRequest.BodyPublishers.ofByteArray(body.bytes())).build();
    }

    Multipart form(String boundary, short[] pcm) {
        var body = new Multipart(boundary).field("model", model).field("response_format", "verbose_json").field("temperature", "0")
                .field("timestamp_granularities[]", "word").field("timestamp_granularities[]", "segment");
        if (!language.isEmpty()) body.field("language", language);
        if (prompt != null && !prompt.isBlank()) body.field("prompt", prompt);
        return body.file("file", "utterance.wav", "audio/wav", Wav.of(pcm));
    }

    static long retryAfterMs(HttpResponse<?> r) {
        var v = r.headers().firstValue("retry-after").orElse("");
        try { return Math.max(1000, (long) (Double.parseDouble(v) * 1000)); } catch (NumberFormatException e) { return 20_000; }
    }

    /** Whisper's text, "" when every segment says it was no speech. */
    static String heard(String json) {
        var o = JsonParser.parseString(json).getAsJsonObject();
        var text = o.has("text") ? o.get("text").getAsString().strip() : "";
        return silence(o) ? "" : text;
    }

    static boolean silence(JsonObject o) {
        if (!o.has("segments") || o.getAsJsonArray("segments").isEmpty()) return false;
        for (var s : o.getAsJsonArray("segments"))
            if (!s.getAsJsonObject().has("no_speech_prob") || s.getAsJsonObject().get("no_speech_prob").getAsDouble() < 0.8) return false;
        return true;
    }

    static int words(String s) { return s == null || s.isBlank() ? 0 : s.strip().split("\\s+").length; }

    static String brief(String body) { return body == null ? "" : body.length() > 160 ? body.substring(0, 160) : body; }
}
