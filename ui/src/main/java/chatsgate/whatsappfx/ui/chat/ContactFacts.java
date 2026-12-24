package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Json;
import com.google.gson.JsonObject;

import module java.base;

/** The lines of a contact card: a label and a value for everything known, and nothing for what is not. */
final class ContactFacts {

    static final String SAVED = "Saved in WhatsApp as", OWN = "Their own name";

    private ContactFacts() {}

    static Map<String, String> of(String phone, String addressBook, JsonObject info) {
        var out = new LinkedHashMap<String, String>();
        var number = phone != null ? phone : Json.str(info, "phone");
        out.put("Phone", number == null ? "not shared with you" : "+" + number);
        put(out, "In your Google contacts", addressBook);
        put(out, SAVED, Json.str(info, "fullName"));
        put(out, OWN, Json.str(info, "pushName"));
        var business = Json.str(info, "verifiedName");
        put(out, "Business", business == null || business.isBlank() ? Json.str(info, "businessName") : business);
        put(out, "About", Json.str(info, "about"));
        return out;
    }

    private static void put(Map<String, String> m, String label, String value) {
        if (value != null && !value.isBlank()) m.put(label, value);
    }

    static String text(String name, Map<String, String> facts) {
        return name + "\n" + facts.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining("\n"));
    }
}
