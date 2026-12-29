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
        var log = Paths2.logFile();
        var files = new ArrayList<Path>();
        for (var i = OLDER; i > 0; i--) files.add(older(log, i));
        files.add(log);
        var lines = new ArrayList<String>();
        for (var f : files) {
            // the decoder of new String replaces bad bytes, where readAllLines would refuse the whole file
            if (Files.isRegularFile(f)) new String(Files.readAllBytes(f), StandardCharsets.UTF_8).lines().forEach(lines::add);
        }
        return group(lines, since);
    }

    public static List<Problem> group(List<String> lines, LocalDate since) {
        var found = new LinkedHashMap<String, Problem>();
        var version = "?";
        for (var line : lines) {
            var m = LINE.matcher(line);
            if (!m.matches()) continue;
            var started = STARTED.matcher(m.group(3));
            if (started.find()) version = started.group(1);
            var level = m.group(2).strip();
            if (level.equals("INFO") || m.group(1).compareTo(since.toString()) < 0) continue;
            var what = mask(m.group(3));
            var seen = version;
            var p = found.get(level + what);
            var versions = p == null ? new TreeSet<String>() : p.versions();
            versions.add(seen);
            found.put(level + what, new Problem(level, what, p == null ? 1 : p.count() + 1, p == null ? m.group(1) : p.first(), m.group(1), versions));
        }
        return found.values().stream().sorted(Comparator.comparingInt(Problem::count).reversed()).toList();
    }

    public static String mask(String s) {
        // what follows these is a list of names: of this PC's numbers, of its sound devices
        s = s.replaceAll("(has \\d+ numbers|there are):.*", "$1: <..>");
        s = s.replaceAll("\\S+@\\S+", "<id>")
                .replaceAll("(?i)\\b[a-z]:\\\\[^:;]*|(?<![\\w.])/(?:Users|home)/[^:;]*", "<path>")
                .replaceAll("'[^']*'|\"[^\"]*\"", "<q>");
        // brackets inside brackets: from the inside out
        for (String before = null; !s.equals(before); ) {
            before = s;
            s = s.replaceAll("\\([^()]*\\)", "<..>").replaceAll("\\{[^{}]*\\}", "<..>");
        }
        s = s.replaceAll("\\b(?=[0-9A-Fa-f]*\\d)[0-9A-Fa-f]{8,}\\b", "<id>").replaceAll("\\+?\\d+", "N");
        return s.length() > WIDTH ? s.substring(0, WIDTH) : s;
    }
}
