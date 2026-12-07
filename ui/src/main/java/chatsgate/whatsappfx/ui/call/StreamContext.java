package chatsgate.whatsappfx.ui.call;

import javafx.scene.Node;

import module java.base;

/** What every bubble of one drawing of the stream shares: the clock, the size of the window, find, the line chosen in edit mode. */
final class StreamContext {

    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H:mm:ss");

    final String contact;
    final BiFunction<Boolean, Double, Node> avatars;
    ZoneId zone = ZoneId.systemDefault();
    long zeroMs;
    double now;
    long nowMs;
    boolean enhancing, narrow, wide;
    String find, selected;
    int current = -1;
    final Map<String, Integer> firstMatch = new HashMap<>();

    StreamContext(String contact, BiFunction<Boolean, Double, Node> avatars) {
        this.contact = contact;
        this.avatars = avatars;
    }

    Node avatar(boolean me, double size) { return avatars.apply(me, size); }

    /** The time of day of a second on the call clock. */
    String hms(double sec) { return TIME.format(Instant.ofEpochMilli(zeroMs + Math.round(sec * 1000)).atZone(zone)); }

    /** Which of the find matches inside this line is the current one, or -1. */
    int matchIn(CallLine l) {
        var first = firstMatch.get(l.id());
        return first == null || current < first ? -1 : current - first;
    }
}
