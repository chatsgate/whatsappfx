package chatsgate.whatsappfx.core.google;

/**
 * What a person is called on screen, in the order a phone uses: the name in your address book (Google), then the name you saved the
 * contact under in WhatsApp, then the name the person gave themselves ("~name", as WhatsApp shows it), then the number.
 */
public final class NameRules {

    private NameRules() { }

    /** Any of the names may be null or blank. {@code digits} is the phone number's digits; the result is never null when it is given. */
    public static String display(String addressBook, String savedName, String businessName, String pushName, String digits) {
        if (has(addressBook)) return addressBook.strip();
        if (has(savedName)) return savedName.strip();
        if (has(businessName)) return businessName.strip();
        if (has(pushName)) return "~" + pushName.strip().replaceFirst("^~", "");
        return digits == null || digits.isBlank() ? null : "+" + digits;
    }

    /** True for a name that is only the person's own ("~name") and so may yield to a better one. */
    public static boolean isPush(String name) {
        return name != null && name.startsWith("~");
    }

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }
}
