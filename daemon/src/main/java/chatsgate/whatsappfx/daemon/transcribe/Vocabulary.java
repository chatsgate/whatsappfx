package chatsgate.whatsappfx.daemon.transcribe;

import module java.base;

/**
 * The names a call is likely to hear, so the speech services spell them right: the other person's name first, then the settings'
 * {@code transcriptionVocabulary}, then the names of the chats this number talks with most. Groq's Whisper takes them as its
 * {@code prompt} (at most 224 tokens), Deepgram's nova-3 as repeated {@code keyterm} parameters (at most 500 tokens; Deepgram
 * advises 20 to 50 terms). Token counts are estimated on the safe side (a letter of a non-Latin script counts as two tokens), so the
 * real count stays under the limits.
 */
public final class Vocabulary {

    static final int GROQ_TOKENS = 200, DEEPGRAM_TOKENS = 450, DEEPGRAM_TERMS = 50, MAX_TERM = 60;

    private Vocabulary() {}

    /** Cleaned (no WhatsApp "~" mark, no bare phone numbers, trimmed), each once whatever its case, most important first. */
    public static List<String> terms(String contact, List<String> configured, List<String> frequent) {
        var seen = new HashSet<String>();
        var out = new ArrayList<String>();
        var all = new ArrayList<String>();
        all.add(contact);
        if (configured != null) all.addAll(configured);
        if (frequent != null) all.addAll(frequent);
        for (var raw : all) {
            var t = clean(raw);
            if (t != null && seen.add(t.toLowerCase(Locale.ROOT))) out.add(t);
        }
        return out;
    }

    static String clean(String raw) {
        if (raw == null) return null;
        var t = raw.strip().replaceFirst("^~\\s*", "").replaceAll("\\s+", " ");
        if (t.isEmpty() || t.length() > MAX_TERM) return null;
        if (t.replaceAll("[\\s+()\\-.]", "").chars().allMatch(Character::isDigit)) return null;
        return t;
    }

    /** A bare list of names, "Asha, Ravi Kumar, Weekend trip", within Groq's prompt limit; null when there is nothing to say. */
    public static String groqPrompt(List<String> terms) {
        var used = new ArrayList<String>();
        var budget = GROQ_TOKENS;
        for (var t : terms) {
            if (!name(t)) continue;
            var cost = tokens(t) + 1;
            if (cost > budget) continue;
            used.add(t);
            budget -= cost;
        }
        return used.isEmpty() ? null : String.join(", ", used);
    }

    /** A chat title that reads as a sentence would lead Whisper into writing sentences of its own. */
    static boolean name(String t) {
        return t.split(" ").length <= 4 && !t.matches(".*[!?;:].*|.*\\p{Ll}{3}\\.(\\s.*)?");
    }

    /** The terms Deepgram takes, within its count and token limits. */
    public static List<String> keyterms(List<String> terms) {
        var out = new ArrayList<String>();
        var budget = DEEPGRAM_TOKENS;
        for (var t : terms) {
            if (out.size() >= DEEPGRAM_TERMS) break;
            var cost = tokens(t);
            if (cost > budget) continue;
            out.add(t);
            budget -= cost;
        }
        return out;
    }

    /** A safe over-estimate: half a token per Latin letter (a rare name splits into many pieces), two per letter of other scripts, one per space or mark. */
    static int tokens(String s) {
        double n = 0;
        for (var i = 0; i < s.length(); ) {
            var cp = s.codePointAt(i);
            i += Character.charCount(cp);
            n += cp < 0x80 ? (Character.isLetterOrDigit(cp) ? 0.5 : 1) : 2;
        }
        return (int) Math.ceil(n) + 1;
    }
}
