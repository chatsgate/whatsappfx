package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Log;

import module java.base;

/**
 * The names of the chats a number talks with most (people and groups, by how many messages they hold), for the vocabulary of call
 * transcription. Read from the index in the background and kept for a few hours, so a call never waits for it; {@link #warm} at start.
 */
public final class CallVocabulary {

    static final int COUNT = 30;
    static final long FRESH_MS = 6 * 3600_000L;
    private static final Map<String, List<String>> NAMES = new ConcurrentHashMap<>();
    private static final Map<String, Long> AT = new ConcurrentHashMap<>();

    private CallVocabulary() {}

    /** What is known now (empty before the first read); starts a new read when it is old. */
    public static List<String> frequent(Hub hub) {
        warm(hub);
        return NAMES.getOrDefault(hub.account, List.of());
    }

    public static void warm(Hub hub) {
        var now = System.currentTimeMillis();
        var at = AT.get(hub.account);
        if (at != null && now - at < FRESH_MS) return;
        AT.put(hub.account, now);
        Thread.ofVirtual().name("wa-vocabulary").start(() -> {
            try {
                NAMES.put(hub.account, top(Queries.chats(hub.index.db(), hub.account, null, 5000)));
            } catch (Exception e) {
                AT.remove(hub.account);
                Log.warn("names for call transcription not read: " + e.getMessage());
            }
        });
    }

    /** The names of the {@value #COUNT} chats with the most messages, unnamed ones and the status feed left out. */
    static List<String> top(List<Map<String, Object>> chats) {
        return chats.stream().filter(c -> c.get("name") != null && !"status@broadcast".equals(c.get("jid")))
                .sorted(Comparator.comparingLong((Map<String, Object> c) -> c.get("messages") instanceof Number n ? n.longValue() : 0).reversed())
                .limit(COUNT).map(c -> String.valueOf(c.get("name"))).toList();
    }
}
