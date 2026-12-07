package chatsgate.whatsappfx.daemon.timeline;

import module java.base;

/** A map that forgets its least recently used entry past {@code max}. Not thread-safe on its own. */
final class Lru<K, V> extends LinkedHashMap<K, V> {

    final int max;

    Lru(int max) {
        super(256, 0.75f, true);
        this.max = max;
    }

    @Override
    protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
        return size() > max;
    }
}
