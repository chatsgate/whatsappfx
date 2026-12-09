package chatsgate.whatsappfx.ui.chat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Times the way WhatsApp shows them: a clock for today, then Yesterday, a weekday, a date. ts is in seconds. */
final class Times {

    static final ZoneId ZONE = ZoneId.systemDefault();
    static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("dd/MM/yy");
    static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("d MMMM yyyy");
    static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE");

    private Times() {}

    static LocalDate date(long ts) {
        return Instant.ofEpochSecond(ts).atZone(ZONE).toLocalDate();
    }

    static String clock(long ts) {
        return ts <= 0 ? "" : CLOCK.format(Instant.ofEpochSecond(ts).atZone(ZONE));
    }

    /** For the chat list. */
    static String list(long ts) {
        if (ts <= 0) return "";
        var d = date(ts);
        var age = LocalDate.now(ZONE).toEpochDay() - d.toEpochDay();
        if (age == 0) return clock(ts);
        if (age == 1) return "Yesterday";
        if (age < 7) return WEEKDAY.format(d);
        return SHORT.format(d);
    }

    /** For the chip over the first message of a day. */
    static String day(long ts) {
        var d = date(ts);
        var age = LocalDate.now(ZONE).toEpochDay() - d.toEpochDay();
        if (age == 0) return "Today";
        if (age == 1) return "Yesterday";
        if (age < 7) return WEEKDAY.format(d);
        return LONG.format(d);
    }

    /**
     * The same messages, albums as one row ({@link Albums}), with {@code day} set where a new calendar day starts and {@code first} where a run from one sender starts
     * (a new day starts one too). A message whose marks change is a copy, so a list cell already showing it is redrawn.
     */
    static List<Msg> layout(List<Msg> in) {
        var rows = Albums.group(in);
        var out = new ArrayList<Msg>(rows.size());
        LocalDate last = null;
        String run = null;
        for (var m : rows) {
            var d = date(m.ts());
            var day = d.equals(last) ? null : day(m.ts());
            var first = day != null || !m.runKey().equals(run);
            out.add(Objects.equals(day, m.day()) && first == m.first() ? m : m.copy().day(day).first(first));
            last = d;
            run = m.runKey();
        }
        return out;
    }
}
