package chatsgate.whatsappfx.wire;

import module java.base;

/**
 * The warnings and errors of the logs, grouped and counted, with ids, numbers, names in quotes or brackets and file paths taken out: what keeps
 * going wrong on a PC, readable by someone who should not see its chats. Reads files only.
 */
public final class Problems {

    public record Problem(String level, String what, int count, String first, String last, Set<String> versions) {}

    private static final Pattern LINE = Pattern.compile("^(\\d{4}-\\d\\d-\\d\\d) \\d\\d:\\d\\d:\\d\\d (INFO |WARN |ERROR) (.*)$");
    private static final Pattern STARTED = Pattern.compile("^started WhatsappFx ([^,]+),");
    static final int WIDTH = 140;
    /** How many full logs are kept beside wa.log. */
    public static final int OLDER = 3;

    /** wa.log -> wa.1.log */
    public static Path older(Path log, int n) {
        var name = log.getFileName().toString();
        var dot = name.lastIndexOf('.');
        return log.resolveSibling(name.substring(0, dot) + "." + n + name.substring(dot));
    }

    private Problems() {}

    /** Most frequent first; only lines of {@code since} or later. */
    public static List<Problem> read(LocalDate since) throws IOException {
        return group(lines(), since, Problems::mask);
    }

    /** The same, cut down to what may leave the PC (see {@link #sendable}), with where the window last froze. */
    public static List<Problem> forSending(LocalDate since) throws IOException {
        var out = new ArrayList<>(group(lines(), since, Problems::sendable));
        var freeze = lastFreeze(Paths2.home().resolve("run"));
        if (freeze != null) out.addFirst(freeze);
        return out;
    }

    private static List<String> lines() throws IOException {
        var log = Paths2.logFile();
        var files = new ArrayList<Path>();
        for (var i = OLDER; i > 0; i--) files.add(older(log, i));
        files.add(log);
        var lines = new ArrayList<String>();
        for (var f : files) {
            // the decoder of new String replaces bad bytes, where readAllLines would refuse the whole file
            if (Files.isRegularFile(f)) new String(Files.readAllBytes(f), StandardCharsets.UTF_8).lines().forEach(lines::add);
        }
        return lines;
    }

    public static List<Problem> group(List<String> lines, LocalDate since, UnaryOperator<String> shape) {
        var found = new LinkedHashMap<String, Problem>();
        var version = "?";
        for (var line : lines) {
            var m = LINE.matcher(line);
            if (!m.matches()) continue;
            var started = STARTED.matcher(m.group(3));
            if (started.find()) version = started.group(1);
            var level = m.group(2).strip();
            if (level.equals("INFO") || m.group(1).compareTo(since.toString()) < 0) continue;
            var what = shape.apply(m.group(3));
            var seen = version;
            var p = found.get(level + what);
            var versions = p == null ? new TreeSet<String>() : p.versions();
            versions.add(seen);
            found.put(level + what, new Problem(level, what, p == null ? 1 : p.count() + 1, p == null ? m.group(1) : p.first(), m.group(1), versions));
        }
        return found.values().stream().sorted(Comparator.comparingInt(Problem::count).reversed()).toList();
    }

    private static final Pattern KIND = Pattern.compile("\\b[A-Za-z0-9_]+(?:Exception|Error)\\b");
    private static final Pattern PLACE = Pattern.compile(" at [A-Za-z0-9_$]+\\.[A-Za-z0-9_$<>]+:\\d+(?: from [A-Za-z0-9_$]+\\.[A-Za-z0-9_$<>]+:\\d+)?$");

    /**
     * A line cut down further, for a report that leaves the PC: our words up to the first colon, where what varies (and what an exception says,
     * which may name a person) begins; then the kinds of exception and the place in the code.
     */
    public static String sendable(String line) {
        var place = PLACE.matcher(line);
        var at = place.find() ? place.group() : "";
        line = line.substring(0, line.length() - at.length());
        var colon = line.indexOf(':');
        var out = mask(colon < 0 ? line : line.substring(0, colon)).strip();
        var kinds = KIND.matcher(line).results().map(MatchResult::group).distinct().filter(k -> !out.contains(k)).limit(4).toList();
        return out + (kinds.isEmpty() ? "" : " [" + String.join(" ", kinds) + "]") + at;
    }

    /** The window thread of the newest freeze file, its code lines only; counted by how many such files are kept. */
    public static Problem lastFreeze(Path run) throws IOException {
        if (!Files.isDirectory(run)) return null;
        List<Path> files;
        try (var all = Files.list(run)) {
            files = all.filter(f -> f.getFileName().toString().matches("freeze-\\d{8}-\\d{6}\\.txt")).sorted().toList();
        }
        if (files.isEmpty()) return null;
        var stack = Files.readAllLines(files.getLast()).stream().dropWhile(l -> !l.startsWith("\"JavaFX Application Thread\"")).skip(1)
                .takeWhile(l -> l.startsWith("    at ")).map(l -> l.substring(7).replaceFirst("^app//", "")).toList();
        var top = Stream.concat(stack.stream().limit(2), stack.stream().filter(l -> l.startsWith("chatsgate.")).limit(3)).toList();
        var day = files.getLast().getFileName().toString().substring(7, 15);
        day = day.substring(0, 4) + "-" + day.substring(4, 6) + "-" + day.substring(6);
        return new Problem("FREEZE", String.join(" < ", top), files.size(), day, day, Set.of());
    }

    public static String mask(String s) {
        // what follows these is a list of names: of this PC's numbers, of its sound devices
        s = s.replaceAll("(has \\d+ numbers|there are):.*", "$1: <..>");
        // file names are made from chats and contacts: nothing that looks like one goes through
        s = s.replaceAll("\\S+\\.(?:ndjson|jsonl?|jpe?g|png|webp|gif|mp4|ogg|opus|m4a|mp3|wav|pdf|md|txt|zip|db|docx?|xlsx?|toml)\\b", "<file>");
        s = s.replaceAll("\\[[^\\[\\]]*\\]", "[..]").replaceAll("(?<=\\bnumber )(?!did\\b)\\S+", "<n>").replaceAll("\\S+@\\S+", "<id>")
                .replaceAll("(?i)\\b[a-z]:\\\\[^:;]*|(?<![\\w.])/(?:Users|home)/[^:;]*", "<path>")
                .replaceAll("(?<![A-Za-z])'[^']*'(?![A-Za-z])|\"[^\"]*\"", "<q>");
        // brackets inside brackets: from the inside out
        for (String before = null; !s.equals(before); ) {
            before = s;
            s = s.replaceAll("\\([^()]*\\)", "<..>").replaceAll("\\{[^{}]*\\}", "<..>");
        }
        s = s.replaceAll("\\b(?=[0-9A-Fa-f]*\\d)[0-9A-Fa-f]{8,}\\b", "<id>").replaceAll("(?<![A-Za-z0-9])\\+?\\d+", "N");
        return s.length() > WIDTH ? s.substring(0, WIDTH) : s;
    }
}
