package chatsgate.whatsappfx.core;

/** One exe for all: the app as it is; or, when the invented WhatsApp's address is given, the app that reaches only that; or a check of the sound. */
public final class StartNative {
    public static void main(String[] a) throws Exception {
        if (System.getProperty("java.home") == null) System.setProperty("java.home", System.getProperty("user.dir")); // Java's sound will not start without one
        if (a.length == 1 && a[0].equals("--audio-check")) AudioCheck.run();
        else if (System.getProperty("WA_STANDIN") != null) StartAtStandIn.main(a);
        else chatsgate.whatsappfx.ui.Launcher.main(a);
    }
}
