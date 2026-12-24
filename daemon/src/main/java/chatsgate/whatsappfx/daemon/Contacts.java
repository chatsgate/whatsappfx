package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import com.google.gson.JsonObject;

import java.util.Map;

/** Saving and renaming a person: written to the phone through WhatsApp, as its own apps do, and taken over here at once. */
public final class Contacts {

    static final int LONGEST = 100;

    private Contacts() {}

    /** The name as it will be saved, or the reason it cannot be. */
    public static String clean(String name) {
        var n = name == null ? "" : name.strip().replaceAll("[\\s\\p{Cntrl}]+", " ");
        if (n.isEmpty()) throw new IllegalArgumentException("Type a name first.");
        if (n.length() > LONGEST) throw new IllegalArgumentException("The name is longer than " + LONGEST + " characters.");
        return n;
    }

    /** Blocks until WhatsApp took it (never on the FX thread). Returns the saved name. */
    public static String save(Hub hub, String jid, String name) throws Exception {
        var clean = clean(name);
        if (hub.archive()) throw new IllegalStateException("This is an imported archive: it is not linked to WhatsApp, so nothing can be saved to a phone.");
        var reply = hub.connector.call("contact.save", Map.of("jid", jid, "name", clean), 90);
        if (!reply.get("ok").getAsBoolean()) throw new IllegalStateException(reply.get("error").getAsString());
        taken(hub, reply.getAsJsonObject("result"));
        return clean;
    }

    static void taken(Hub hub, JsonObject saved) {
        hub.ingest.contact(saved);
        ChatInfo.forget(hub.account);
        var l = hub.onChatState; // an open chat list is read again
        if (l != null) l.accept("");
    }
}
