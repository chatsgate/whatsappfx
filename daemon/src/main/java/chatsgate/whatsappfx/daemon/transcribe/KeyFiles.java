package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

import module java.base;

/**
 * Where the Deepgram and Groq keys come from, as the Settings window shows it: the speechfx key files the PC's speech tools share
 * ({@code <folder>/<provider>_keys.xml}, one {@code <provider>_key account=".." enabled="y|n">} per key), or the environment.
 * Keys are added, removed and switched off with speechfx's own key manager; this class only reads. What it says never holds a key
 * or any part of one: only where keys come from and how many.
 */
public final class KeyFiles {

    public static final List<String> PROVIDERS = List.of("deepgram", "groq");

    private KeyFiles() {}

    public static Path folder(Config c) {
        return c.transcriptionKeysFolder().isBlank() ? ApiKeys.defaultFolder() : Path.of(c.transcriptionKeysFolder());
    }

    public static Path file(String provider, Path folder) { return folder.resolve(provider + "_keys.xml"); }

    /** "from the environment (DEEPGRAM_API_KEY): 1 key", "<file>: 3 usable keys, 1 switched off", or "no key (<file> not found)". */
    public static String status(String provider, Path folder) {
        var env = provider.toUpperCase(Locale.ROOT) + "_API_KEY";
        var e = System.getenv(env);
        if (e != null && !e.isBlank()) return "from the environment (" + env + "): 1 key; the key file is not read while it is set";
        var f = file(provider, folder);
        if (!Files.isRegularFile(f)) return "no key (" + f + " not found)";
        try {
            var all = entries(provider, f);
            var on = all.stream().filter(Entry::enabled).count();
            return f + ": " + (on == 0 ? "no usable key" : on + (on == 1 ? " usable key" : " usable keys")) + (all.size() > on ? ", " + (all.size() - on) + " switched off" : "");
        } catch (Exception x) {
            return f + " cannot be read (" + x.getClass().getSimpleName() + ")";
        }
    }

    record Entry(String value, boolean enabled) {}

    /** Every key of the file, on or off ({@link ApiKeys#enabled}, as speechfx reads the flag). */
    static List<Entry> entries(String provider, Path f) throws Exception {
        var dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        var nodes = dbf.newDocumentBuilder().parse(f.toFile()).getElementsByTagName(provider + "_key");
        var out = new ArrayList<Entry>();
        for (var i = 0; i < nodes.getLength(); i++) {
            var e = (Element) nodes.item(i);
            var v = e.getTextContent().strip();
            if (!v.isEmpty()) out.add(new Entry(v, ApiKeys.enabled(e.getAttribute("enabled"))));
        }
        return out;
    }
}
