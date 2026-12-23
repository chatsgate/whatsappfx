package chatsgate.whatsappfx.ui.chat;

import javafx.collections.ObservableList;

import java.util.List;
import java.util.function.BiPredicate;

/**
 * A list on screen made equal to a new one by touching only what differs (PRP 002H): replacing every row makes the view build all its
 * rows again and jump. Rows that are the same keep their object, so the selection and what a row has already read stay.
 */
final class Sync {

    private Sync() {}

    static <T> boolean equal(List<T> now, List<T> want, BiPredicate<T, T> same) {
        if (now.size() != want.size()) return false;
        for (var i = 0; i < now.size(); i++) if (!same.test(now.get(i), want.get(i))) return false;
        return true;
    }

    static <T> void to(ObservableList<T> now, List<T> want, BiPredicate<T, T> same) {
        int head = 0, max = Math.min(now.size(), want.size());
        while (head < max && same.test(now.get(head), want.get(head))) head++;
        int tail = 0;
        while (tail < max - head && same.test(now.get(now.size() - 1 - tail), want.get(want.size() - 1 - tail))) tail++;
        var gone = now.size() - head - tail;
        var fresh = List.copyOf(want.subList(head, want.size() - tail));
        var over = Math.min(gone, fresh.size());
        for (var i = 0; i < over; i++) if (!same.test(now.get(head + i), fresh.get(i))) now.set(head + i, fresh.get(i));
        if (gone > over) now.remove(head + over, head + gone);
        else if (fresh.size() > over) now.addAll(head + over, fresh.subList(over, fresh.size()));
    }
}
