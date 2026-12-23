package chatsgate.whatsappfx.ui.chat;

import java.util.LinkedHashMap;
import java.util.function.ToLongFunction;

/** Things kept by name up to a number of bytes together: when more come, the ones not asked for the longest go. Not thread-safe. */
final class Kept<V> {

    final long max;
    final ToLongFunction<V> size;
    final LinkedHashMap<String, V> map = new LinkedHashMap<>(64, 0.75f, true);
    long bytes;

    Kept(long max, ToLongFunction<V> size) {
        this.max = max;
        this.size = size;
    }

    V get(String key) { return map.get(key); }

    void put(String key, V v) {
        remove(key);
        map.put(key, v);
        bytes += size.applyAsLong(v);
        while (bytes > max && map.size() > 1) remove(map.firstEntry().getKey());
    }

    void remove(String key) {
        var was = map.remove(key);
        if (was != null) bytes -= size.applyAsLong(was);
    }

    void clear() {
        map.clear();
        bytes = 0;
    }
}
