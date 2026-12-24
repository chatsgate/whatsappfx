package chatsgate.whatsappfx.core.ai;

import chatsgate.whatsappfx.core.Config;

import module java.base;

/** Where a draft is asked for: the provider, its address and the model. A value, fixed when the request starts. */
public record AiTarget(AiProvider provider, String base, String model) {

    private static final Set<String> HERE = Set.of("localhost", "127.0.0.1", "[::1]");

    public static AiTarget of(Config c) {
        var p = AiProvider.of(c.aiProvider());
        var model = c.aiModel(p.id);
        return new AiTarget(p, p == AiProvider.OTHER ? c.aiAddress() : p.base, model.isBlank() ? p.model : model);
    }

    /** What a person calls it: the provider's name, or the host of an address of their own. */
    public String label() {
        return provider == AiProvider.OTHER && addressProblem(base) == null ? URI.create(base).getHost() : provider.label;
    }

    /** What the person's yes stands for: this provider, or this very address. */
    public String agreement() {
        return provider == AiProvider.OTHER ? "other " + URI.create(base).getAuthority() : provider.id;
    }

    /** Why nothing can be asked yet, in plain words, or null. */
    public String problem() {
        var bad = provider == AiProvider.OTHER ? addressProblem(base) : null;
        return bad != null ? bad : model.isBlank() ? "No model is chosen yet." : null;
    }

    URI endpoint() {
        var path = provider == AiProvider.ANTHROPIC ? "/messages" : "/chat/completions";
        var b = base.replaceAll("/+$", "");
        return URI.create(b.endsWith(path) ? b : b + path);
    }

    /** An address of the person's own: https, or http only on this computer, since the key and the messages travel to it. Null when it is good. */
    public static String addressProblem(String address) {
        if (address == null || address.isBlank()) return "No address is set yet.";
        try {
            var u = new URI(address.strip());
            if (u.getHost() == null || u.getUserInfo() != null || u.getQuery() != null || u.getFragment() != null) return "This is not a full address, such as https://ai.example.com/v1.";
            if ("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()) && HERE.contains(u.getHost().toLowerCase(Locale.ROOT))) return null;
            return "The address must start with https://. Only a program on this computer may use http://.";
        } catch (URISyntaxException e) {
            return "This is not a full address, such as https://ai.example.com/v1.";
        }
    }
}
