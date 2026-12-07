package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.JsonParser;
import javafx.application.Platform;

import module java.base;

/**
 * "Check for updates" (tray menu and Settings, About): the update the exes already do themselves, through jr. It runs
 * {@code whatsappfx -Xjr:update -Xjr:batch} and the same for whatsappcli beside it, which fetch a newer release when there is one,
 * check it, and replace the exe even while it runs; the new version starts next time. A development build (its jar is a file
 * in a build folder, not a release download) says so instead of failing.
 */
public final class SelfUpdate {

    static final String JR = "io.github.jarrunner.jr.", EXE = JR + "exe", JAR_URL = JR + "jar.sources.0.url", JAR_PATH = JR + "jar.sources.0.path";
    static final long TIMEOUT_S = 300;
    /** The child must not wait for input. */
    static final String NULL_DEVICE = System.getProperty("os.name", "").startsWith("Windows") ? "NUL" : "/dev/null";
    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    private SelfUpdate() {}

    /** Off the FX thread; {@code said} gets one line now ("Checking…") and one when it is done, on the FX thread. */
    public static void run(Consumer<String> said) {
        if (!RUNNING.compareAndSet(false, true)) { said.accept("Already checking for updates…"); return; }
        said.accept("Checking for updates…");
        Thread.ofVirtual().name("wa-update").start(() -> {
            String line;
            try {
                line = update();
            } catch (RuntimeException e) {
                line = "Update check failed: " + e.getMessage();
            } finally {
                RUNNING.set(false);
            }
            Log.info("update: " + line);
            var out = line;
            Platform.runLater(() -> said.accept(out));
        });
    }

    /** What happened, in one line. Blocks while jr downloads. */
    static String update() {
        var exe = System.getProperty(EXE);
        if (exe == null || exe.isBlank()) return "Not started from the whatsappfx program (a jar or a test run), so there is nothing to update here.";
        if (System.getProperty(JAR_URL) == null) {
            var path = System.getProperty(JAR_PATH);
            return "This is a development build" + (path == null ? "" : " (it runs " + path + ")") + ": it does not update itself. Build it again from the source, or install a release.";
        }
        var app = Path.of(exe);
        var cli = app.resolveSibling(app.getFileName().toString().replace("whatsappfx", "whatsappcli"));
        var said = "WhatsappFx: " + run(app);
        return Files.isRegularFile(cli) ? said + "  whatsappcli: " + run(cli) : said + "  (whatsappcli is not beside it, so it was not updated)";
    }

    /** jr's own answer for one exe: its message, or why there was none. */
    static String run(Path exe) {
        try {
            var p = new ProcessBuilder(exe.toString(), "-Xjr:update", "-Xjr:batch")
                    .redirectInput(ProcessBuilder.Redirect.from(new File(NULL_DEVICE))).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            var out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!p.waitFor(TIMEOUT_S, TimeUnit.SECONDS)) { p.destroyForcibly(); return "no answer within " + TIMEOUT_S + " s."; }
            return answer(out, p.exitValue());
        } catch (IOException e) {
            return "could not run " + exe.getFileName() + ": " + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted.";
        }
    }

    /** The one JSON line jr prints with -Xjr:batch: {"status":"updated|current|error",...,"message":"..."}. */
    static String answer(String out, int code) {
        for (var line : out.lines().toList().reversed()) {
            if (!line.strip().startsWith("{")) continue;
            try {
                var o = JsonParser.parseString(line.strip()).getAsJsonObject();
                if (o.has("message")) return o.get("message").getAsString();
                if (o.has("status")) return o.get("status").getAsString();
            } catch (RuntimeException ignored) {
                // not jr's line
            }
        }
        return code == 0 ? "done." : "the update did not run (exit " + code + ").";
    }
}
