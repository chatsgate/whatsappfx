package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The limit on decoded profile pictures (PRP 001H): by bytes, the ones not looked at the longest go first. */
class KeptTest {

    @Test
    void theOldestGoWhenItIsFull() {
        var k = new Kept<byte[]>(100, b -> b.length);
        for (var n : new String[]{"a", "b", "c"}) k.put(n, new byte[30]);
        assertNotNull(k.get("a")); // looked at: b is the oldest now
        k.put("d", new byte[30]);
        assertNull(k.get("b"));
        assertNotNull(k.get("a"));
        assertEquals(90, k.bytes);
        k.put("d", new byte[10]); // replaced, not counted twice
        assertEquals(70, k.bytes);
        k.remove("a");
        k.remove("not there");
        assertEquals(40, k.bytes);
        k.put("huge", new byte[500]);
        assertNotNull(k.get("huge"));
        assertEquals(1, k.map.size());
        k.clear();
        assertEquals(0, k.bytes);
    }
}
