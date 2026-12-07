package chatsgate.whatsappfx.daemon.forward;

import com.google.gson.JsonObject;

import module java.base;

/** What forwarding needs from the app: the connector, and a download that waits for its file. A test passes fakes. */
public interface Ports {

    /** The connector's reply: {@code ok}, and {@code result} or {@code error}. */
    JsonObject call(String cmd, Map<String, Object> args, long timeoutSeconds) throws Exception;

    /** The attachment of message {@code id} downloaded to this PC; throws, with the reason, when WhatsApp no longer has it. */
    Path fetch(String chat, String id) throws Exception;
}
