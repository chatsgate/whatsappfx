package chatsgate.whatsappfx.core.ai;

/**
 * Who writes the drafts, with the person's own key. All but Anthropic take the same chat call ({@code <base>/chat/completions});
 * Anthropic has its messages call. The default models are the ones each provider's documentation named in December 2026.
 */
public enum AiProvider {

    GROQ("groq", "Groq", "https://api.groq.com/openai/v1", "openai/gpt-oss-120b", "console.groq.com/keys"),
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1", "gpt-6.1-terra", "platform.openai.com/api-keys"),
    GEMINI("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-helium", "aistudio.google.com/apikey"),
    ANTHROPIC("anthropic", "Anthropic", "https://api.anthropic.com/v1", "claude-opus-5-6", "platform.claude.com/settings/keys"),
    OTHER("other", "Other", "", "", "");

    public final String id, label, base, model, keysAt;

    AiProvider(String id, String label, String base, String model, String keysAt) {
        this.id = id;
        this.label = label;
        this.base = base;
        this.model = model;
        this.keysAt = keysAt;
    }

    public static AiProvider of(String id) {
        for (var p : values()) if (p.id.equalsIgnoreCase(id)) return p;
        return GROQ;
    }
}
