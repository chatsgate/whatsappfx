package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import com.google.gson.JsonObject;

/** Why this number cannot connect, in words for a person: null when nothing is known to be wrong. */
public final class LinkTrouble {

    private LinkTrouble() {}

    public static final String OUTDATED = "WhatsApp no longer accepts this version of WhatsappFx, so it cannot link, send or receive. "
            + "Update WhatsappFx to the newest version and start it again.";

    public static final String PASSKEY = "WhatsApp asks for a passkey to link this number, and WhatsappFx cannot give one yet, so the number cannot be linked here for now. "
            + "Nothing is wrong with your phone or your internet connection.";

    /** Not wrong, but the number is silent meanwhile: the first start after 0.3.16. */
    public static final String MOVING = "WhatsappFx is taking over this number's login from the earlier version. This happens once and takes a moment; please leave it running.";

    /** What is wrong after this connector event, given what was wrong before it. */
    public static String after(String before, String event, JsonObject data) {
        return switch (event) {
            case "outdated" -> OUTDATED;
            case "passkey" -> PASSKEY;
            case "moving" -> MOVING;
            case "movefailed" -> Json.str(data, "text");
            case "connectfailure" -> refused(Json.str(data, "reason"), Json.str(data, "message"));
            case "ready", "connected", "pair", "session.reset" -> null;
            default -> before;
        };
    }

    static String refused(String reason, String message) {
        var why = reason == null || reason.isBlank() ? "no reason given" : reason;
        if (message != null && !message.isBlank() && !message.equals(why)) why += ", " + message;
        return "WhatsApp refused the connection (" + why + "). Nothing is sent or received until it connects. "
                + "Check the internet connection and restart WhatsappFx; if it stays, update WhatsappFx.";
    }
}
