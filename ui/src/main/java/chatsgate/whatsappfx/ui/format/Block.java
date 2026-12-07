package chatsgate.whatsappfx.ui.format;

import module java.base;

/**
 * One line of a message as WhatsApp shows it: its kind, how deep a list item sits (0 at the left), the marker shown before an item
 * ("•" or "3."), and its runs. A {@link Kind#CODE} block holds every line of its ``` block as one run. Compared whole in the tests.
 */
public record Block(Kind kind, int level, String marker, List<Run> runs) {

    public String text() {
        var sb = new StringBuilder();
        for (var r : runs) sb.append(r.text());
        return sb.toString();
    }
}
