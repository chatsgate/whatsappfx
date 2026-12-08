package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import com.google.gson.JsonObject;

/** Why this number cannot connect, in words for a person: null when nothing is known to be wrong. */
public final class LinkTrouble {

    private LinkTrouble() {}

    public static final String OUTDATED = "WhatsApp no longer accepts this version of WhatsappFx, so it cannot link, send or receive. "
            + "Update WhatsappFx to the newest version and start it again.";

    /** What is wrong after this connector event, given what was wrong before it. */
    public static String after(String before, String event, JsonObject data) {
        return switch (event) {
            case "outdated" -> OUTDATED;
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
