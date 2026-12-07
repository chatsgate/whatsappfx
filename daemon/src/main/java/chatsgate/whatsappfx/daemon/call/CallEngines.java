package chatsgate.whatsappfx.daemon.call;

import com.google.gson.JsonObject;
import chatsgate.whatsappfx.daemon.Hub;

/**
 * The call engine of a number, from the {@code calls} setting (or WHATSAPPFX_CALLS): "live" is the connector's own engine, which
 * answers and places voice calls once the connector says it can; "stub" is the pretend one, for working on the window and the tap;
 * anything else is none, and calls are taken on the phone as before.
 */
public final class CallEngines {

    private CallEngines() {}

    public static CallControl of(Hub hub) {
        return switch (hub.config.callsMode()) {
            case "live" -> ConnectorCallEngine.of(hub);
            case "stub" -> StubCallEngine.INSTANCE;
            default -> NoCallEngine.INSTANCE;
        };
    }

    /** A {@code callstate} event from the connector, on its reader thread. */
    public static void onState(Hub hub, JsonObject data) {
        if (data != null && "live".equals(hub.config.callsMode())) ConnectorCallEngine.of(hub).onState(data);
    }
}
