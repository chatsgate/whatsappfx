package chatsgate.whatsappfx.wire;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Pure file operations, no daemon: finds sound files from the user's own installed WhatsApp (or any folder they point
 * at), maps them to this app's events and converts them into {@code <home>/sounds/<event>.wav}. Nothing is shipped or
 * written into any repository; the files exist only on the machine of the person who ran the import.
 */
public final class SoundImport {

    /** The events the app can play, in the order they are listed. */
    public static final List<String> EVENTS = List.of("message-in", "message-sent", "call-ring", "call-ringback", "call-end", "notification");

    private SoundImport() {}

    public static Path dir() {
        return Paths2.home().resolve("sounds");
    }

    /** The imported file for an event, if there is one. */
    public static Path file(String event) {
        var p = dir().resolve(event + ".wav");
        return Files.isRegularFile(p) ? p : null;
    }

    public record Candidate(Path path, long size, double seconds, String guess) {}

    static final Map<String, String> GUESS = new LinkedHashMap<>();
    static {
        GUESS.put("(^|[^a-z])(pn|incoming|message|msg|notif_?in)([^a-z]|$)", "message-in");
        GUESS.put("sent|send|outgoing", "message-sent");
        GUESS.put("ringback|ring_?back|dial", "call-ringback");
        GUESS.put("ringtone|ring", "call-ring");
        GUESS.put("hangup|hang_up|end|disconnect", "call-end");
        GUESS.put("notification|notify", "notification");
    }

    static final List<String> EXT = List.of(".wav", ".mp3", ".ogg", ".opus", ".m4a", ".aac", ".wma", ".caf");

    /** Folders where an installed WhatsApp Desktop keeps sounds; unreadable or missing ones are skipped. */
    public static List<Path> defaultRoots() {
        var out = new ArrayList<Path>();
        var pf = System.getenv("ProgramFiles");
        if (pf != null) {
            var apps = Path.of(pf, "WindowsApps");
            try (Stream<Path> s = Files.list(apps)) {
                s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("5319275a.whatsappdesktop_")).forEach(out::add);
            } catch (IOException | RuntimeException ignored) { /* not readable without admin: reported by the caller */ }
        }
        // The Store build's folder cannot be LISTED in WindowsApps without admin, but its own path can be read: ask Windows where it is.
        var loc = run(List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", "(Get-AppxPackage *WhatsAppDesktop* | Select-Object -First 1).InstallLocation"), 30);
        if (loc != null && !loc.isBlank()) out.add(Path.of(loc.trim()));
        var local = System.getenv("LOCALAPPDATA");
        var roaming = System.getenv("APPDATA");
        if (local != null) {
            out.add(Path.of(local, "WhatsApp"));
            try (Stream<Path> s = Files.list(Path.of(local, "Packages"))) {
                s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).contains("whatsapp")).forEach(out::add);
            } catch (IOException | RuntimeException ignored) { }
        }
        if (roaming != null) out.add(Path.of(roaming, "WhatsApp"));
        return out;
    }

    /** Every audio file under the roots (a file given as a root counts as itself), with a guessed event. */
    public static List<Candidate> find(List<Path> roots) {
        var out = new ArrayList<Candidate>();
        for (var root : roots) {
            if (Files.isRegularFile(root)) { add(out, root); continue; }
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> s = Files.walk(root, 8)) {
                s.filter(Files::isRegularFile).filter(p -> isAudio(p)).forEach(p -> add(out, p));
            } catch (IOException | RuntimeException ignored) { }
        }
        return out;
    }

    static boolean isAudio(Path p) {
        var n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        return EXT.stream().anyMatch(n::endsWith);
    }

    static void add(List<Candidate> out, Path p) {
        try {
            out.add(new Candidate(p, Files.size(p), duration(p), guess(p.getFileName().toString())));
        } catch (IOException ignored) { }
    }

    /** First rule that matches the file name wins; null when none does. */
    public static String guess(String name) {
        var n = name.toLowerCase(Locale.ROOT).replace('-', '_').replace('.', '_');
        for (var e : GUESS.entrySet()) if (java.util.regex.Pattern.compile(e.getKey()).matcher(n).find()) return e.getValue();
        return null;
    }

    /** The default mapping: each event to the first candidate guessed for it. */
    public static Map<String, Path> autoMap(List<Candidate> cs) {
        var m = new LinkedHashMap<String, Path>();
        for (var c : cs) if (c.guess() != null) m.putIfAbsent(c.guess(), c.path());
        return m;
    }

    public static boolean hasFfmpeg() {
        return run(List.of("ffmpeg", "-version"), 10) != null;
    }

    /** Seconds, or -1 when ffprobe is not on the PATH. */
    static double duration(Path p) {
        var o = run(List.of("ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", p.toString()), 15);
        try { return o == null ? -1 : Double.parseDouble(o.trim()); } catch (NumberFormatException e) { return -1; }
    }

    static String run(List<String> cmd, int seconds) {
        try {
            var pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            pr.getOutputStream().close();
            var out = new String(pr.getInputStream().readAllBytes());
            if (!pr.waitFor(seconds, TimeUnit.SECONDS)) { pr.destroyForcibly(); return null; }
            return pr.exitValue() == 0 ? out : null;
        } catch (IOException | InterruptedException | RuntimeException e) {
            return null;
        }
    }

    /** Copies (a .wav) or converts (anything else, needs ffmpeg) one source into the sounds folder. Returns a message. */
    public static String install(String event, Path src) throws IOException {
        if (!EVENTS.contains(event)) throw new IOException("unknown event '" + event + "'; events: " + String.join(", ", EVENTS));
        if (!Files.isRegularFile(src)) throw new IOException("no such file: " + src);
        Files.createDirectories(dir());
        var dst = dir().resolve(event + ".wav");
        if (src.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav")) {
            Files.copy(src, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return event + " <- " + src.getFileName() + " (copied)";
        }
        if (!hasFfmpeg()) return event + ": " + src.getFileName() + " is not a .wav and ffmpeg is not on the PATH; skipped";
        var tmp = dir().resolve(event + ".tmp.wav");
        var r = run(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString(), "-ar", "44100", "-ac", "2", "-c:a", "pcm_s16le", tmp.toString()), 60);
        if (r == null || !Files.isRegularFile(tmp)) { Files.deleteIfExists(tmp); return event + ": ffmpeg could not convert " + src.getFileName(); }
        PatientMove.move(tmp, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return event + " <- " + src.getFileName() + " (converted)";
    }

    /** Deletes every imported sound; the app falls back to its built-in chimes. Returns how many were removed. */
    public static int reset() throws IOException {
        int n = 0;
        for (var e : EVENTS) if (Files.deleteIfExists(dir().resolve(e + ".wav"))) n++;
        return n;
    }
}
