package chatsgate.whatsappfx.ui.call;

import module java.base;

/** The short count on the ended screen: words, who spoke how much, talking at once, how much Groq improved, what you corrected. */
final class TranscriptStats {

    private TranscriptStats() {}

    static String of(TranscriptModel m, StreamLayout layout, String contact) {
        var lines = m.ordered().stream().filter(l -> !l.echo() && !l.partial()).toList();
        var words = lines.stream().mapToInt(CallLine::words).sum();
        var mine = lines.stream().filter(CallLine::me).mapToInt(CallLine::words).sum();
        var out = new ArrayList<String>();
        out.add(String.format(Locale.ROOT, "%,d words", words));
        if (words > 0) {
            var me = Math.round(100.0 * mine / words);
            out.add(contact + " " + (100 - me) + " %");
            out.add("you " + me + " %");
        }
        var both = layout == null ? 0 : layout.blocks.stream().filter(b -> b instanceof Bracket).count();
        if (both > 0) out.add("spoke at the same time " + (both == 1 ? "once" : both + " times"));
        var cloud = lines.stream().filter(l -> !l.local() && !l.groq()).toList();
        if (!cloud.isEmpty()) out.add(Math.round(100.0 * cloud.stream().filter(CallLine::enhanced).count() / cloud.size()) + " % enhanced by Groq");
        var local = lines.stream().filter(CallLine::local).count();
        if (local > 0) out.add(local + " lines written on this " + chatsgate.whatsappfx.wire.Os.DEVICE);
        var fixed = lines.stream().filter(CallLine::corrected).count();
        if (fixed > 0) out.add(fixed == 1 ? "1 line corrected by you" : fixed + " lines corrected by you");
        return String.join(" · ", out);
    }

    /** Lines still waiting for Groq's text when the call ended. */
    static long refining(TranscriptModel m, boolean enhancing, long nowMs) {
        return m.lines.values().stream().filter(l -> l.refining(enhancing, nowMs)).count();
    }
}
