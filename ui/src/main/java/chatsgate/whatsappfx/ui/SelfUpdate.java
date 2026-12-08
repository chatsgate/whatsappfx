package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jarrunner.jr.apputils.JrApp;
import jarrunner.jr.apputils.Updater;
import javafx.application.Platform;

import module java.base;

/**
 * "Check for updates" (tray menu and Settings, About): the update the exes already do themselves, through jr. It says which
 * version runs, then runs {@code whatsappfx -Xjr:update -Xjr:batch} and the same for whatsappcli beside it, which fetch a newer
 * release when there is one, check it, and replace the exe even while it runs; the new version starts next time. A development
 * build says so instead of failing.
 */
public final class SelfUpdate {

    static final long TIMEOUT_S = 300;
    /** The child must not wait for input. */
    static final String NULL_DEVICE = System.getProperty("os.name", "").startsWith("Windows") ? "NUL" : "/dev/null";
    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    private SelfUpdate() {}

    /** Off the FX thread; {@code said} gets one line now (the version, "Checking…") and one when it is done, on the FX thread. */
    public static void run(Consumer<String> said) {
        var build = AppVersion.now();
        if (!build.release()) { said.accept(UpdateText.notUpdatable(build)); return; }
        if (!RUNNING.compareAndSet(false, true)) { said.accept("Already checking for updates…"); return; }
        said.accept(UpdateText.checking(build));
        Thread.ofVirtual().name("wa-update").start(() -> {
            String line;
            try {
                line = update(build);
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
    static String update(AppBuild b) {
        if (!b.release()) return UpdateText.notUpdatable(b);
        return UpdateText.result(own(Path.of(b.exe())), b.cliPresent() ? run(Path.of(b.cli())) : null);
    }

    /** This program's own update through jr-apputils, which also clears the old version's jar from jr's cache. */
    private static JrAnswer own(Path exe) {
        if (!JrApp.exe().map(exe::equals).orElse(false)) return run(exe);
        var r = Updater.run(true, true);
        return new JrAnswer().status(r.status().name().toLowerCase(Locale.ROOT)).version(r.version()).latest(r.latest()).message(r.message());
    }

    /** jr's own answer for one exe, or why there was none. */
    static JrAnswer run(Path exe) {
        try {
            var p = new ProcessBuilder(exe.toString(), "-Xjr:update", "-Xjr:batch")
                    .redirectInput(ProcessBuilder.Redirect.from(new File(NULL_DEVICE))).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            var out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!p.waitFor(TIMEOUT_S, TimeUnit.SECONDS)) { p.destroyForcibly(); return JrAnswer.error("no answer within " + TIMEOUT_S + " s."); }
            return answer(out, p.exitValue());
        } catch (IOException e) {
            return JrAnswer.error("could not run " + exe.getFileName() + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return JrAnswer.error("interrupted.");
        }
    }

    /** The one JSON line jr prints with -Xjr:batch: {"status":"updated|current|error","version":..,"latest":..,"message":..}. */
    static JrAnswer answer(String out, int code) {
        for (var line : out.lines().toList().reversed()) {
            if (!line.strip().startsWith("{")) continue;
            try {
                var o = JsonParser.parseString(line.strip()).getAsJsonObject();
                if (!o.has("status")) continue;
                return new JrAnswer().status(text(o, "status")).version(text(o, "version")).latest(text(o, "latest")).message(text(o, "message"));
            } catch (RuntimeException ignored) {
                // not jr's line
            }
        }
        return JrAnswer.error(code == 0 ? "jr said nothing (exit 0)." : "the update did not run (exit " + code + ").");
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
    }
}
