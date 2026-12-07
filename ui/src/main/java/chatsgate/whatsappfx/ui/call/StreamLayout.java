package chatsgate.whatsappfx.ui.call;

import module java.base;

/**
 * Lays the lines of both people out as one stream (layout B): in the order they started; two lines that cross in time go in one
 * bracket, and a quick back-and-forth of short turns stays in it until a silence of {@link #CHAIN_GAP} seconds; a very short
 * interjection inside the other's line is a chip, not a bubble; an echo of the other side follows the line it repeats; the window's
 * notes sit at their time. {@link #cuts} are the ticks inside a line where the other person started.
 */
final class StreamLayout {

    static final double MIN_CROSS = 0.15, CHAIN_GAP = 1.5, QUICK_S = 2.5, CHIP_S = 1.0, CHIP_SLACK = 0.3;
    static final int CHIP_WORDS = 2;

    final List<Block> blocks = new ArrayList<>();
    final Map<String, List<Cut>> cuts = new HashMap<>();
    final double now;

    StreamLayout(double now) { this.now = now; }

    static StreamLayout of(Collection<CallLine> lines, List<Note> notes, double now) {
        var out = new StreamLayout(now);
        var all = lines.stream().sorted(Comparator.comparingDouble(CallLine::start)).toList();
        var chipsOf = new LinkedHashMap<String, List<CallLine>>();
        var echoesOf = new LinkedHashMap<String, List<CallLine>>();
        var main = new ArrayList<CallLine>();
        for (var l : all) {
            var host = l.echo() ? null : out.hostOf(l, all);
            if (l.echo()) echoesOf.computeIfAbsent(l.echoOf, k -> new ArrayList<>()).add(l);
            else if (host != null) {
                chipsOf.computeIfAbsent(host.id(), k -> new ArrayList<>()).add(l);
                out.cut(host, l.start(), null);
            } else main.add(l);
        }
        var pending = new ArrayDeque<>(notes.stream().sorted(Comparator.comparingDouble(Note::at)).toList());
        for (var b : out.group(main)) {
            while (!pending.isEmpty() && pending.peek().at() <= b.at()) out.blocks.add(pending.poll());
            out.blocks.add(b);
            for (var l : members(b)) {
                for (var e : echoesOf.getOrDefault(l.id(), List.of())) out.blocks.add(new One(e));
                echoesOf.remove(l.id());
            }
            for (var l : members(b)) for (var c : chipsOf.getOrDefault(l.id(), List.of())) out.blocks.add(new Chip(c));
        }
        echoesOf.values().forEach(es -> es.forEach(e -> out.blocks.add(new One(e))));
        out.blocks.addAll(pending);
        return out;
    }

    static List<CallLine> members(Block b) {
        return switch (b) {
            case One o -> List.of(o.line());
            case Bracket g -> g.lines();
            case Chip c -> List.of(c.line());
            case Note n -> List.of();
        };
    }

    /** The line of the other person a short interjection was said inside, or null when it is a line of its own. */
    CallLine hostOf(CallLine c, List<CallLine> all) {
        if (c.partial() || c.length() >= CHIP_S || c.words() > CHIP_WORDS || c.words() == 0) return null;
        for (var h : all)
            if (h != c && h.me() != c.me() && !h.echo() && h.length() >= CHIP_S && h.start() < c.start() && c.end() <= h.endBy(now) + CHIP_SLACK) return h;
        return null;
    }

    List<Block> group(List<CallLine> main) {
        var out = new ArrayList<Block>();
        for (var i = 0; i < main.size(); ) {
            var l = main.get(i);
            var n = i + 1 < main.size() ? main.get(i + 1) : null;
            if (n == null || n.me() == l.me() || cross(l, n) < MIN_CROSS) {
                out.add(new One(l));
                i++;
                continue;
            }
            var g = new ArrayList<>(List.of(l, n));
            var end = Math.max(l.endBy(now), n.endBy(now));
            var j = i + 2;
            for (; j < main.size(); j++) {
                var x = main.get(j);
                var last = g.getLast();
                var crosses = g.stream().anyMatch(m -> m.me() != x.me() && cross(m, x) >= MIN_CROSS);
                var quick = x.start() < end + CHAIN_GAP && x.me() != last.me() && quick(x) && quick(last);
                if (!crosses && !quick) break;
                g.add(x);
                end = Math.max(end, x.endBy(now));
            }
            for (var a : g) for (var b : g) if (a.me() != b.me() && a.start() < b.start() && b.start() < a.endBy(now) - MIN_CROSS) cut(a, b.start(), b.speaker() + " from here");
            out.add(new Bracket(List.copyOf(g), g.stream().anyMatch(CallLine::partial)));
            i = j;
        }
        return out;
    }

    boolean quick(CallLine l) { return !l.partial() && l.length() <= QUICK_S; }

    double cross(CallLine a, CallLine b) { return Math.min(a.endBy(now), b.endBy(now)) - Math.max(a.start(), b.start()); }

    void cut(CallLine host, double at, String label) {
        var list = cuts.computeIfAbsent(host.id(), k -> new ArrayList<>());
        if (list.stream().noneMatch(c -> Math.abs(c.at() - at) < 0.05)) list.add(new Cut(at, label));
    }
}
