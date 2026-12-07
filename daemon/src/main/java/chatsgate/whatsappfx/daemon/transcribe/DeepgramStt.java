package chatsgate.whatsappfx.daemon.transcribe;

import module java.base;
import module java.net.http;

/**
 * Live speech to text by Deepgram's streaming API: one websocket per voice, 16 kHz linear16, interim results, endpointing and
 * utterance-end events, a keep-alive while no audio flows, and a reconnect that sends again the audio Deepgram had not finished.
 * A stream that cannot be kept up (no key accepted, offline, repeated failures) reports {@link Listener#failed}.
 */
public final class DeepgramStt implements SpeechToText {

    public static final URI ENDPOINT = URI.create("wss://api.deepgram.com/v1/listen");
    static final int ENDPOINTING_MS = 500, UTTERANCE_END_MS = 1200;

    final URI endpoint;
    final ApiKeys keys;
    final String model, language;
    /** Names to spell right ({@link Vocabulary#keyterms}); sent only to nova-3, the model that takes them. */
    final List<String> keyterms;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    final Set<DeepgramStream> open = ConcurrentHashMap.newKeySet();

    public DeepgramStt(URI endpoint, ApiKeys keys, String model, String language) {
        this(endpoint, keys, model, language, List.of());
    }

    /** {@code language}: blank or "auto" is Deepgram's multilingual mode ("multi"); else a code like "en" or "hi". */
    public DeepgramStt(URI endpoint, ApiKeys keys, String model, String language, List<String> keyterms) {
        this.endpoint = endpoint;
        this.keys = keys;
        this.model = model;
        var l = language == null ? "" : language.strip();
        this.language = l.isEmpty() || l.equalsIgnoreCase("auto") ? "multi" : l;
        this.keyterms = List.copyOf(keyterms);
    }

    @Override public String name() { return "deepgram " + model; }

    URI uri() {
        var q = new StringBuilder("?model=" + model + "&language=" + language + "&encoding=linear16&sample_rate=16000&channels=1"
                + "&interim_results=true&endpointing=" + ENDPOINTING_MS + "&utterance_end_ms=" + UTTERANCE_END_MS + "&smart_format=true&punctuate=true");
        if (model.startsWith("nova-3")) for (var t : keyterms) q.append("&keyterm=").append(URLEncoder.encode(t, StandardCharsets.UTF_8));
        return URI.create(endpoint + q.toString());
    }

    @Override
    public Stream open(Listener listener) {
        var s = new DeepgramStream(this, listener);
        open.add(s);
        return s.start();
    }

    @Override
    public void close() {
        for (var s : List.copyOf(open)) s.close();
    }
}
