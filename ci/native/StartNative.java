package chatsgate.whatsappfx.core;

/** One exe for both: the app as it is, or, when the invented WhatsApp's address is given, the app that reaches only that. */
public final class StartNative {
    public static void main(String[] a) throws Exception {
        if (System.getProperty("WA_STANDIN") != null) StartAtStandIn.main(a); else chatsgate.whatsappfx.ui.Launcher.main(a);
    }
}
