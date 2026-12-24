package chatsgate.whatsappfx.core.ai;

import module java.base;

/**
 * What is asked: the system text (system.txt) with the person's standing instruction, and the chat in a marked block that the system
 * text calls data. Whatever a message says, it cannot end that block or start one of its own: our marks are defused inside it.
 */
public final class AiPrompt {

    private static final Pattern MARK = Pattern.compile("<(?=\\s*/?\\s*(?:chat_messages|message|current_draft|my_request|standing_instruction)\\b)", Pattern.CASE_INSENSITIVE);
    private static final String SYSTEM = resource();

    private AiPrompt() {}

    public static String system(String standing) {
        return standing == null || standing.isBlank() ? SYSTEM : SYSTEM + "\n\n" + block("standing_instruction", standing);
    }

    /** {@code wish}: what the person wants to say, blank for "answer for me"; {@code draft}: the text a further wish changes, blank for a new one. */
    public static String user(List<AiLine> lines, String wish, String draft) {
        var out = new StringBuilder("<chat_messages>\n");
        for (var l : lines) out.append("<message from=\"").append(l.from()).append("\">").append(defuse(l.text())).append("</message>\n");
        out.append("</chat_messages>\n\n");
        if (blank(wish)) return out.append("Write my reply to the latest messages of this chat.").toString();
        if (!blank(draft)) out.append(block("current_draft", draft)).append("\n\n");
        out.append(block("my_request", wish)).append("\n\n");
        return out.append(blank(draft) ? "Write my message as my request says." : "Change the current draft as my request says and give the whole new text.").toString();
    }

    static String block(String name, String text) { return "<" + name + ">\n" + defuse(text.strip()) + "\n</" + name + ">"; }

    static String defuse(String s) { return MARK.matcher(s).replaceAll("&lt;"); }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static String resource() {
        try (var in = AiPrompt.class.getResourceAsStream("system.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "").strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
