package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.ai.AiLine;
import chatsgate.whatsappfx.ui.format.PhoneNumbers;

import module java.base;

/**
 * The messages of a chat as they go to the AI provider: the last few with words in them, oldest first. No media (a caption is words),
 * no calls, nothing deleted. People are "Me" and "Them", in a group "Person 1", "Person 2"; a mention becomes the person's number in
 * that count, or "@someone"; phone numbers in the words are taken out. A name somebody typed stays as typed.
 */
final class AiLines {

    static final String NUMBER = "[phone number]";
    /** What is left of long digit runs after {@link PhoneNumbers}: numbers inside links (wa.me/...) and ids that may be one. */
    private static final Pattern DIGITS = Pattern.compile("(?<![0-9])\\+?[0-9]{9,15}(?![0-9])"),
            NAMED = Pattern.compile(People.OPEN + "@([^" + People.CLOSE + "]*)" + People.CLOSE);

    private AiLines() {}

    static List<AiLine> of(List<Msg> messages, boolean group, int last) {
        var said = messages.stream().filter(m -> !m.deleted() && m.call() == null && words(m)).toList();
        said = said.subList(Math.max(0, said.size() - last), said.size());
        var people = new LinkedHashMap<String, String>();
        var names = new HashMap<String, String>();
        for (var m : said) if (group && !m.fromMe()) {
            var p = people.computeIfAbsent(String.valueOf(m.sender()), k -> "Person " + (people.size() + 1));
            if (m.who() != null) names.putIfAbsent(m.who(), p);
        }
        return said.stream().map(m -> new AiLine(m.fromMe() ? "Me" : group ? people.get(String.valueOf(m.sender())) : "Them", clean(m.text(), names))).toList();
    }

    /** An attachment without a caption has only a stand-in line ("📎 document  name.pdf") or nothing: not words. */
    private static boolean words(Msg m) {
        return m.text() != null && !m.text().isBlank() && !(m.pic() == null && m.text().startsWith("📎 "));
    }

    static String clean(String text, Map<String, String> names) {
        var s = NAMED.matcher(text).replaceAll(r -> Matcher.quoteReplacement("@" + names.getOrDefault(r.group(1), "someone")));
        s = People.MENTION.matcher(People.plain(s)).replaceAll("@someone");
        var found = PhoneNumbers.in(s);
        for (var i = found.size() - 1; i >= 0; i--) s = s.substring(0, found.get(i).start()) + NUMBER + s.substring(found.get(i).end());
        return DIGITS.matcher(s).replaceAll(Matcher.quoteReplacement(NUMBER)).strip();
    }
}
