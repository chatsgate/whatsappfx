package chatsgate.whatsappfx.daemon.call;

import com.google.gson.JsonObject;
import chatsgate.whatsappfx.core.Connector;

import java.util.Map;

/** One connector verb, answering its result or throwing its error. A seam, so the engine can be driven without a connector. */
@FunctionalInterface
public interface ConnectorVerbs {

    JsonObject call(String cmd, Map<String, Object> args) throws Exception;

    static ConnectorVerbs of(Connector connector) {
        return (cmd, args) -> {
            var r = connector.call(cmd, args, 40);
            if (!r.get("ok").getAsBoolean()) throw new IllegalStateException(r.get("error").getAsString());
            return r.has("result") && r.get("result").isJsonObject() ? r.getAsJsonObject("result") : new JsonObject();
        };
    }
}
