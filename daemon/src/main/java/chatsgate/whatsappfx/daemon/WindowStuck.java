package chatsgate.whatsappfx.daemon;

/**
 * Whether the window thread answers, as the UI's freeze watch last saw it. While it does not, no approval window can be shown, so a
 * command-line quit is let through without one rather than left waiting on a window that never comes (PRP 002A).
 */
public final class WindowStuck {

    /** Seconds a stuck window thread must have lasted before quit goes without asking. */
    public static final long QUIT_AFTER_S = 10;

    private static volatile long since;

    private WindowStuck() {}

    /** The window thread has not answered since this moment (millis). */
    public static void since(long millis) { since = millis; }

    /** It answers again. */
    public static void answering() { since = 0; }

    /** How long it has not answered, 0 when it answers. */
    public static long seconds() {
        var s = since;
        return s == 0 ? 0 : (System.currentTimeMillis() - s) / 1000;
    }
}
