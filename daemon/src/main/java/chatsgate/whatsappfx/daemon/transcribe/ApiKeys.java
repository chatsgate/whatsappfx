package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

import module java.base;

/**
 * The API keys of one speech provider, read in this process and never written anywhere: the environment variable
 * ({@code DEEPGRAM_API_KEY}, {@code GROQ_API_KEY}) when set, else the enabled keys of {@code <folder>/<provider>_keys.xml}, the
 * file the PC's other speech tools share ({@code <provider>_key} elements; {@link #enabled} says which are on, as speechfx reads it). Keys are tried in turn
 * from a random one; a refused key is dropped for the run, a throttled one rests. Logs name a key only by {@link #id}.
 */
public final class ApiKeys {

    final String provider, source;
    final List<String> keys;
    final Map<String, Long> restUntil = new ConcurrentHashMap<>();
    final Set<String> refused = ConcurrentHashMap.newKeySet();
    int next;

    ApiKeys(String provider, String source, List<String> keys) {
        this.provider = provider;
        this.source = source;
        this.keys = keys;
        this.next = keys.isEmpty() ? 0 : new Random().nextInt(keys.size());
    }

    /** Given keys, tried in the order given. */
    public static ApiKeys of(String provider, List<String> keys) {
        var k = new ApiKeys(provider, "given", List.copyOf(keys));
        k.next = 0;
        return k;
    }

    public static Path defaultFolder() { return Path.of(System.getProperty("user.home"), "speechfx", "keys"); }

    public static ApiKeys load(String provider, Path folder) {
        var env = System.getenv(provider.toUpperCase(Locale.ROOT) + "_API_KEY");
        if (env != null && !env.isBlank()) return new ApiKeys(provider, "environment " + provider.toUpperCase(Locale.ROOT) + "_API_KEY", List.of(env.strip()));
        var file = folder.resolve(provider + "_keys.xml");
        if (!Files.isRegularFile(file)) return new ApiKeys(provider, "no " + file, List.of());
        try {
            var f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            var nodes = f.newDocumentBuilder().parse(file.toFile()).getElementsByTagName(provider + "_key");
            var out = new ArrayList<String>();
            for (var i = 0; i < nodes.getLength(); i++) {
                var e = (Element) nodes.item(i);
                var v = e.getTextContent().strip();
                if (!v.isEmpty() && enabled(e.getAttribute("enabled"))) out.add(v);
            }
            return new ApiKeys(provider, file + " (" + out.size() + " enabled)", List.copyOf(out));
        } catch (Exception e) {
            Log.warn(provider + " keys unreadable in " + file + ": " + e.getClass().getSimpleName());
            return new ApiKeys(provider, "unreadable " + file, List.of());
        }
    }

    /**
     * A key's {@code enabled} attribute as speechfx reads it (ApiKey.isEnabled): on when it is missing, empty or "y" in any case;
     * any other value ("n", "no", "false" ...) switches the key off.
     */
    static boolean enabled(String attribute) {
        return attribute == null || attribute.isEmpty() || attribute.equalsIgnoreCase("y");
    }

    public boolean isEmpty() { return keys.isEmpty(); }
    public int size() { return keys.size(); }
    public String source() { return source; }
    public String provider() { return provider; }

    /** The next key not refused and not resting; when all rest, the one free soonest; null when none is left. */
    public synchronized String pick() {
        var now = System.currentTimeMillis();
        String soonest = null;
        for (var i = 0; i < keys.size(); i++) {
            var k = keys.get((next + i) % keys.size());
            if (refused.contains(k)) continue;
            if (restUntil.getOrDefault(k, 0L) <= now) { next = (next + i + 1) % keys.size(); return k; }
            if (soonest == null || restUntil.get(k) < restUntil.get(soonest)) soonest = k;
        }
        return soonest;
    }

    public long restFor(String key) { return Math.max(0, restUntil.getOrDefault(key, 0L) - System.currentTimeMillis()); }

    public void rest(String key, long ms) {
        restUntil.put(key, System.currentTimeMillis() + ms);
        Log.info(provider + " key #" + id(key) + " throttled, resting " + ms / 1000 + " s");
    }

    public void refuse(String key) {
        refused.add(key);
        Log.warn(provider + " key #" + id(key) + " refused; " + (keys.size() - refused.size()) + " left");
    }

    public boolean allRefused() { return refused.size() >= keys.size(); }

    /** A short hash, safe to log. */
    public static String id(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)), 0, 4);
        } catch (NoSuchAlgorithmException e) {
            return "?";
        }
    }
}
