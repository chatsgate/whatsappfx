package chatsgate.whatsappfx.ui.chat;

import javafx.collections.FXCollections;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SyncTest {

    @Test
    void alwaysEndsEqualAndTouchesLittle() {
        var random = new Random(7);
        for (var round = 0; round < 2000; round++) {
            var a = numbers(random);
            var b = numbers(random);
            var now = FXCollections.observableArrayList(a);
            Sync.to(now, b, Integer::equals);
            assertEquals(b, now);
        }
        var now = FXCollections.observableArrayList(List.of(1, 2, 3, 4, 5));
        var touched = new AtomicInteger();
        now.addListener((javafx.collections.ListChangeListener<Integer>) c -> { while (c.next()) touched.addAndGet(c.getAddedSize() + c.getRemovedSize()); });
        Sync.to(now, List.of(1, 2, 3, 4, 5, 6), Integer::equals);
        assertEquals(1, touched.get(), "a new last message is one row, not all of them");
        Sync.to(now, List.of(1, 2, 3, 4, 5, 6), Integer::equals);
        assertEquals(1, touched.get());
    }

    static List<Integer> numbers(Random r) {
        var out = new ArrayList<Integer>();
        for (var i = r.nextInt(7); i > 0; i--) out.add(r.nextInt(4));
        return out;
    }
}
