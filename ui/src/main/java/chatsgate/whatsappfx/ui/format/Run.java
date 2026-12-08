package chatsgate.whatsappfx.ui.format;

/**
 * A piece of one line with one look: its text (markers already taken out) and its flags. {@code href} is the address of a link, or a phone number as written.
 * Compared whole in the tests, so a record.
 */
public record Run(String text, int flags, String href) {

    public static final int BOLD = 1, ITALIC = 2, STRIKE = 4, MONO = 8, CODE = 16, LINK = 32, MENTION = 64, PHONE = 128;

    public boolean is(int flag) { return (flags & flag) != 0; }

    public static Run of(String text, int flags) { return new Run(text, flags, null); }
}
