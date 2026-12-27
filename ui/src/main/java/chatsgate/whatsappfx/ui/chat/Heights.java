package chatsgate.whatsappfx.ui.chat;

import java.util.Arrays;

/**
 * How high every row of a {@link RowList} is: measured when it is first needed, remembered until its item or the width changes; the
 * others count with the average. With {@code same} one measured row stands for all, however many there are.
 */
final class Heights {

    final boolean same;
    private double[] high = new double[16];
    private int size, known;
    private double sum, average = 48, width = -1;

    Heights(boolean same) { this.same = same; }

    /** 0 when not measured. */
    double get(int i) { return same ? known > 0 ? average : 0 : high[i]; }

    void set(int i, double h) {
        if (same) { known = 1; average = h; return; }
        if (high[i] > 0) { sum -= high[i]; known--; }
        high[i] = h;
        if (h > 0) { sum += h; known++; }
        if (known > 0) average = sum / known;
    }

    double or(int i) { return get(i) > 0 ? get(i) : average; }

    double average() { return average; }

    double total() { return same ? size * average : sum + (size - known) * average; }

    double before(int row) {
        if (same) return row * average;
        var y = 0.0;
        for (var i = 0; i < row; i++) y += or(i);
        return y;
    }

    /** The row at {@code y} from the top of all. */
    int at(double y) {
        if (same) return Math.clamp((long) (y / average), 0, Math.max(0, size - 1));
        var i = 0;
        for (var left = y; i < size - 1 && (left -= or(i)) >= 0; ) i++;
        return i;
    }

    /** Another width wraps the words anew. */
    void width(double now) {
        if (now == width) return;
        width = now;
        forget(0, size);
    }

    void forget(int from, int to) {
        if (!same) for (var i = from; i < to; i++) set(i, 0);
    }

    void insert(int at, int n) {
        if (!same && n > 0) {
            if (size + n > high.length) high = Arrays.copyOf(high, Math.max(size + n, high.length * 3 / 2));
            System.arraycopy(high, at, high, at + n, size - at);
            Arrays.fill(high, at, at + n, 0);
        }
        size += n;
    }

    void remove(int at, int n) {
        if (!same && n > 0) {
            forget(at, at + n);
            System.arraycopy(high, at + n, high, at, size - at - n);
            Arrays.fill(high, size - n, size, 0);
        }
        size -= n;
    }
}
