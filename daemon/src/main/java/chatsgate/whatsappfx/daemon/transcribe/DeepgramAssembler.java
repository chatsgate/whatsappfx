package chatsgate.whatsappfx.daemon.transcribe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Deepgram's results of one voice turned into utterances: final segments are collected until {@code speech_final} or an
 * {@code UtteranceEnd} closes the utterance (or it passes {@link #MAX_SEC}); interim text shows as a partial on top of what is
 * collected. Times are seconds of the stream: the socket's own times plus where its audio began.
 */
final class DeepgramAssembler {

    static final double MAX_SEC = 15;

    final SpeechToText.Listener out;
    final StringBuilder text = new StringBuilder();
    double start = Double.NaN, end;
    double finalEnd;

    DeepgramAssembler(SpeechToText.Listener out) { this.out = out; }

    /** One server message of a socket whose first sample was at {@code baseSec} of the stream. */
    synchronized void message(String json, double baseSec) {
        var o = JsonParser.parseString(json).getAsJsonObject();
        var type = o.has("type") ? o.get("type").getAsString() : "";
        switch (type) {
            case "Results" -> results(o, baseSec);
            case "UtteranceEnd" -> flush();
            default -> { }
        }
    }

    void results(JsonObject o, double base) {
        var alt = o.getAsJsonObject("channel").getAsJsonArray("alternatives").get(0).getAsJsonObject();
        var said = alt.has("transcript") ? alt.get("transcript").getAsString().strip() : "";
        var words = alt.has("words") ? alt.getAsJsonArray("words") : new JsonArray();
        var segStart = base + o.get("start").getAsDouble();
        var first = words.isEmpty() ? segStart : base + words.get(0).getAsJsonObject().get("start").getAsDouble();
        var last = words.isEmpty() ? segStart + o.get("duration").getAsDouble() : base + words.get(words.size() - 1).getAsJsonObject().get("end").getAsDouble();
        if (o.get("is_final").getAsBoolean()) {
            finalEnd = segStart + o.get("duration").getAsDouble();
            if (!said.isEmpty()) {
                if (text.isEmpty()) start = first;
                else text.append(' ');
                text.append(said);
                end = last;
            }
            var speechFinal = o.has("speech_final") && o.get("speech_final").getAsBoolean();
            if (speechFinal || (!text.isEmpty() && end - start > MAX_SEC)) flush();
            else if (!text.isEmpty()) out.partial(text.toString(), start);
        } else if (!said.isEmpty()) {
            out.partial(text.isEmpty() ? said : text + " " + said, text.isEmpty() ? first : start);
        }
    }

    /** Closes the utterance being collected, if any. */
    synchronized void flush() {
        if (text.isEmpty()) return;
        out.fin(text.toString(), start, end);
        text.setLength(0);
        start = Double.NaN;
    }

    /** Where Deepgram's final results reached, seconds of the stream: audio after it has to be sent again after a reconnect. */
    synchronized double finalEnd() { return finalEnd; }
}
