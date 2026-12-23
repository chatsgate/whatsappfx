package chatsgate.whatsappfx.daemon;

import module java.base;

/**
 * The listing rows of a person's two addresses made one list, newest first. A message that WhatsApp sent under both (history sent
 * again after a new link) is shown once: the copy under the first address, with what only the other copy knows.
 */
public final class Twins {

    private static final List<String> FILE = List.of("mediaState", "localPath", "localSha256");

    private Twins() {}

    /** {@code parts}: each newest first. {@code whole}: the list never ends inside a second, so the next page can start before its last time. */
    public static List<Map<String, Object>> newest(List<List<Map<String, Object>>> parts, int limit, boolean whole) {
        if (parts.size() == 1) return parts.getFirst();
        var all = new ArrayList<Map<String, Object>>();
        for (var p : parts) all.addAll(p);
        all.sort(Comparator.comparingLong((Map<String, Object> r) -> ts(r)).reversed());
        var out = once(all);
        var end = Math.min(limit, out.size());
        while (whole && end > 0 && end < out.size() && ts(out.get(end)) == ts(out.get(end - 1))) end++;
        return end == out.size() ? out : new ArrayList<>(out.subList(0, end));
    }

    public static List<Map<String, Object>> once(List<Map<String, Object>> rows) {
        var kept = new LinkedHashMap<Object, Map<String, Object>>();
        for (var r : rows) {
            var id = r.get("id");
            var had = kept.putIfAbsent(id == null ? r : id, r);
            if (had != null && had != r) absorb(had, r);
        }
        return new ArrayList<>(kept.values());
    }

    private static void absorb(Map<String, Object> kept, Map<String, Object> twin) {
        if (Boolean.TRUE.equals(twin.get("starred"))) kept.put("starred", true);
        if (kept.get("reaction") == null && twin.get("reaction") != null) kept.put("reaction", twin.get("reaction"));
        if (kept.get("mediaKind") != null && "done".equals(twin.get("mediaState")) && !"done".equals(kept.get("mediaState")))
            for (var k : FILE) kept.put(k, twin.get(k));
    }

    private static long ts(Map<String, Object> r) {
        return r.get("ts") instanceof Number n ? n.longValue() : 0;
    }
}
