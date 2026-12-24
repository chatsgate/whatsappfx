package chatsgate.whatsappfx.core.ai;

import chatsgate.whatsappfx.core.Json;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import module java.base;

/** A provider's answer read: the draft, or in plain words why there is none. The provider's own error text is never shown or logged, since it can repeat a part of the key. */
final class AiAnswer {

    private AiAnswer() {}

    /** The draft's text. Throws {@link AiProblem} when the answer holds none. */
    static String text(AiTarget t, String body) throws AiProblem {
        String text;
        try {
            var o = JsonParser.parseString(body).getAsJsonObject();
            text = t.provider() == AiProvider.ANTHROPIC ? anthropic(t, o) : chat(t, o);
        } catch (RuntimeException e) {
            throw new AiProblem(t.label() + " answered in a form this app does not understand.");
        }
        // some open models write their thinking in front of the answer
        text = text == null ? "" : text.replaceFirst("(?s)^\\s*<think>.*?</think>", "").strip();
        if (text.isEmpty()) throw new AiProblem(t.label() + " gave no text. Try again, or another model.");
        return text;
    }

    private static String anthropic(AiTarget t, JsonObject o) throws AiProblem {
        if ("refusal".equals(Json.str(o, "stop_reason"))) throw declined(t);
        var out = new StringBuilder();
        for (var b : o.getAsJsonArray("content")) if ("text".equals(Json.str(b.getAsJsonObject(), "type"))) out.append(Json.str(b.getAsJsonObject(), "text"));
        return out.toString();
    }

    private static String chat(AiTarget t, JsonObject o) throws AiProblem {
        var m = o.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message");
        if (Json.str(m, "refusal") != null) throw declined(t);
        if (!(m.get("content") instanceof JsonArray parts)) return Json.str(m, "content");
        var out = new StringBuilder();
        for (var p : parts) if (p.getAsJsonObject().has("text")) out.append(Json.str(p.getAsJsonObject(), "text"));
        return out.toString();
    }

    private static AiProblem declined(AiTarget t) { return new AiProblem(t.label() + " declined to write this one."); }

    /** What a refused request means; {@code body} is only looked into, never repeated. */
    static AiProblem refused(AiTarget t, int status, String body) {
        var who = t.label();
        var b = body == null ? "" : body.toLowerCase(Locale.ROOT);
        var wrongKey = who + " did not accept the key. Check it in Settings, AI replies.";
        var noQuota = who + " has no quota left for this key, or too many requests came at once. Wait a little, or check your plan with " + who + ".";
        return new AiProblem(switch (status) {
            case 401 -> wrongKey;
            case 403 -> who + " does not allow this with your key. Check the key and the model in Settings, AI replies.";
            case 402, 429 -> noQuota;
            case 400 -> b.contains("api_key_invalid") || b.contains("api key not valid") || b.contains("valid api key") ? wrongKey : b.contains("credit balance") || b.contains("quota") ? noQuota
                    : who + " did not accept the request. Check the model (" + t.model() + ") in Settings, AI replies.";
            case 404 -> who + " does not know the model " + t.model() + ". Check it in Settings, AI replies" + (t.provider() == AiProvider.OTHER ? ", and the address." : ".");
            case 413 -> "The messages are too long for " + who + ". Send fewer of them.";
            default -> status >= 500 ? who + " has trouble of its own just now. Try again in a little while." : who + " did not accept the request (" + status + ").";
        });
    }
}
