package chatsgate.whatsappfx.ui.call;

import java.util.List;
import java.util.function.DoubleFunction;

/**
 * Lines spoken at the same time, held together by the amber bracket: two people talking at once, or a quick back-and-forth chained
 * until a silence. Dashed while one of them is still speaking ({@code live}).
 */
record Bracket(List<CallLine> lines, boolean live) implements Block {

    @Override public double at() { return lines.getFirst().start(); }

    String key() { return "g" + lines.getFirst().id(); }

    /** The words over the bracket; {@code hms} turns a call-clock second into the time of day. */
    String label(DoubleFunction<String> hms, double now) {
        var a = lines.get(0);
        var b = lines.get(1);
        var both = Math.max(a.start(), b.start());
        if (live) return lines.size() > 2 ? "Quick exchange now · since " + hms.apply(a.start()) + " · " + lines.size() + " turns"
                : "Both speaking now · since " + hms.apply(both);
        if (lines.size() > 2) {
            var last = lines.stream().mapToDouble(l -> l.endBy(now)).max().orElse(a.end());
            return "Quick exchange · " + hms.apply(a.start()) + " to " + hms.apply(last) + " · " + lines.size() + " turns";
        }
        var until = Math.min(a.endBy(now), b.endBy(now));
        return "Spoke at the same time · " + hms.apply(both) + " to " + hms.apply(until) + " (" + Math.max(1, Math.round(until - both)) + " s)";
    }
}
