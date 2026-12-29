package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Paths2;
import chatsgate.whatsappfx.wire.Problems;
import chatsgate.whatsappfx.wire.Version;
import com.google.gson.Gson;

import module java.base;
import module java.net.http;

/**
 * Anonymous bug reports, on unless {@code bugReports = false} in the settings: once a day the counts of what went wrong in the last two weeks.
 * A report carries the fixed words of each warning, the kind of exception and the place in the code, never what an exception said; no name,
 * number or message. What was sent last is kept in run/last-report.json, to be looked at. Release builds only.
 */
public final class BugReports {

    static final String SERVER = "https://whatsappfx-reports.ivan-velikanov-dev.workers.dev/v1/report";
    private static final int ROWS = 80, DAYS = 14;

    private BugReports() {}

    public static void start(Config config) {
        // a release is numbered x.y.z; a build from source says 1.0 or dev
        var url = System.getenv().getOrDefault("WHATSAPPFX_REPORT_URL", Version.current().matches("\\d+\\.\\d+\\.\\d+.*") ? SERVER : "");
        if (url.isEmpty()) return;
        Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("wa-bug-reports").factory())
                .scheduleWithFixedDelay(() -> send(config, url), 10, 24 * 60, TimeUnit.MINUTES);
    }

    static void send(Config config, String url) {
        if (!config.bugReports()) return;
        try {
            var run = Paths2.home().resolve("run");
            var body = report(installId(run), Problems.forSending(LocalDate.now().minusDays(DAYS)));
            if (body == null) return;
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                    .header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build()) {
                var status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
                if (status == 200) Files.writeString(run.resolve("last-report.json"), body);
                else Log.info("bug report not taken: HTTP " + status);
            }
        } catch (Exception e) {
            // offline is ordinary, and a report about failing to report would feed itself
            Log.info("bug report not sent: " + e.getClass().getSimpleName());
        }
    }

    /** null when there is nothing to tell. */
    static String report(String install, List<Problems.Problem> problems) {
        if (problems.isEmpty()) return null;
        var rows = problems.stream().limit(ROWS).map(p -> Map.of("level", p.level(), "what", p.what(), "count", p.count(),
                "first", p.first(), "last", p.last(), "versions", String.join(",", p.versions()))).toList();
        return new Gson().toJson(Map.of("install", install, "version", Version.current(),
                "os", System.getProperty("os.name") + " " + System.getProperty("os.arch"), "problems", rows));
    }

    /** A random number made once on this PC, only so that reports of one PC are not counted as many. */
    static String installId(Path run) throws IOException {
        var file = run.resolve("install-id");
        if (Files.isRegularFile(file)) return Files.readString(file).strip();
        Files.createDirectories(run);
        var id = UUID.randomUUID().toString().replace("-", "");
        Files.writeString(file, id);
        return id;
    }
}
