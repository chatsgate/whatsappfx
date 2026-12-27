package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

class HeightsTest {

    /** Against a plain list of heights, through thousands of random changes. */
    @Test
    void sameAsAPlainList() {
        var r = new Random(3);
        var h = new Heights(false);
        var plain = new ArrayList<Double>();
        for (var step = 0; step < 5000; step++) {
            var at = r.nextInt(plain.size() + 1);
            switch (r.nextInt(4)) {
                case 0 -> { var n = r.nextInt(5); h.insert(at, n); plain.addAll(at, Collections.nCopies(n, 0.0)); }
                case 1 -> { var n = Math.min(r.nextInt(4), plain.size() - at); h.remove(at, n); plain.subList(at, at + n).clear(); }
                default -> { if (at < plain.size()) { var x = 20.0 + r.nextInt(300); h.set(at, x); plain.set(at, x); } }
            }
            var i = 0;
            for (var p : plain) assertEquals(p, h.get(i++));
            assertEquals(plain.stream().mapToDouble(p -> p > 0 ? p : h.average()).sum(), h.total(), 0.01);
        }
        for (var i = 0; i < plain.size(); i++) assertEquals(i, h.at(h.before(i) + 1));
    }

    @Test
    void oneHeightForAll() {
        var h = new Heights(true);
        h.insert(0, 48_000);
        h.set(7, 66);
        assertEquals(48_000 * 66.0, h.total());
        assertEquals(100, h.at(6600));
        assertEquals(47_999, h.at(1e9));
    }

    @Test
    void whereARowIsAfterAChange() {
        assertEquals(2, RowList.moved(2, 5, 1, 0));
        assertEquals(-1, RowList.moved(5, 5, 1, 0));
        assertEquals(9, RowList.moved(7, 5, 1, 3));
    }
}
