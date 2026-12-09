package chatsgate.whatsappfx.ui.call;

/**
 * A person's name as the call window draws it in its own text (header, pills, face, speaker labels): the same name without emoji.
 * A contact saved with a string of emoji after the name made the call window on a Mac come up blank white (PRP 0028), the one
 * window that drew such a name as plain label text; the chat windows draw emoji as pictures. The system's title bar still carries
 * the full name. A name made only of emoji reads "Contact".
 */
final class Names {

    private Names() {}

    static String plain(String name) {
        if (name == null) return "Contact";
        var sb = new StringBuilder();
        name.codePoints().filter(cp -> !emoji(cp)).forEach(sb::appendCodePoint);
        var s = sb.toString().replaceAll("\\s+", " ").strip();
        return s.isEmpty() || s.equals("~") ? "Contact" : s;
    }

    static boolean emoji(int cp) {
        return cp >= 0x1F000 && cp <= 0x1FAFF || cp >= 0x2600 && cp <= 0x27BF || cp >= 0x2B00 && cp <= 0x2BFF
                || cp >= 0x231A && cp <= 0x231B || cp >= 0x23E9 && cp <= 0x23FA || cp >= 0x1F3FB && cp <= 0x1F3FF
                || cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 || cp >= 0xE0020 && cp <= 0xE007F;
    }
}
