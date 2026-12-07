package chatsgate.whatsappfx.core.google;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;

/** One entry of the People API's answer (a connection or an other-contact), reduced to what matching needs. */
public final class PeopleParser {

    /** {@code deleted}: the sync reported the entry removed. {@code phones}: international digits. */
    public record Entry(String resource, String name, java.util.List<String> phones, boolean deleted) { }

    private PeopleParser() { }

    /** Null when the person is neither deleted nor has a name and a usable phone number. */
    public static Entry parse(JsonObject p, String defaultCountry) {
        var resource = str(p, "resourceName");
        if (resource == null) return null;
        var deleted = p.has("metadata") && p.get("metadata").isJsonObject() && bool(p.getAsJsonObject("metadata"), "deleted");
        if (deleted) return new Entry(resource, null, java.util.List.of(), true);
        var name = displayName(p);
        var phones = new LinkedHashSet<String>();
        if (p.has("phoneNumbers") && p.get("phoneNumbers").isJsonArray())
            for (var e : p.getAsJsonArray("phoneNumbers")) {
                var o = e.getAsJsonObject();
                // canonicalForm is Google's own E.164 for the number; the typed value is the fallback
                var canon = str(o, "canonicalForm");
                var d = canon != null ? Phones.e164(canon, null) : null;
                if (d == null) d = Phones.e164(str(o, "value"), defaultCountry);
                if (d != null) phones.add(d);
            }
        if (name == null || phones.isEmpty()) return null;
        return new Entry(resource, name, new ArrayList<>(phones), false);
    }

    private static String displayName(JsonObject p) {
        if (p.has("names") && p.get("names").isJsonArray())
            for (var e : p.getAsJsonArray("names")) {
                var n = str(e.getAsJsonObject(), "displayName");
                if (n != null) return n;
            }
        if (p.has("nicknames") && p.get("nicknames").isJsonArray())
            for (var e : p.getAsJsonArray("nicknames")) {
                var n = str(e.getAsJsonObject(), "value");
                if (n != null) return n;
            }
        if (p.has("organizations") && p.get("organizations").isJsonArray())
            for (var e : p.getAsJsonArray("organizations")) {
                var n = str(e.getAsJsonObject(), "name");
                if (n != null) return n;
            }
        return null;
    }

    private static String str(JsonObject o, String k) {
        if (!o.has(k) || !o.get(k).isJsonPrimitive()) return null;
        var s = o.get(k).getAsString();
        return s.isBlank() ? null : s.strip();
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }
}
