package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Autostart;
import chatsgate.whatsappfx.wire.DaemonClient;
import chatsgate.whatsappfx.wire.Os;
import jarrunner.jr.apputils.Install;

import module java.base;

/**
 * {@code whatsappfx install} on a Mac: WhatsappFx.app in ~/Applications and the command in ~/.local/bin, written by jr from the
 * binary that is running. It replaces what the old install.sh made (a script in ~/.local/bin and a jar in
 * ~/.local/share/whatsappfx) and points an existing start-at-logon agent at the new binary. The data folder
 * ~/chatsgate/whatsappfx is not touched.
 */
final class MacInstall {

    private MacInstall() {}

    static int run() {
        if (!Os.MAC) {
            System.err.println("install is for the Mac. On Windows keep whatsappfx.exe and whatsappcli.exe in one folder on your PATH.");
            return 1;
        }
        if (AppVersion.prop(AppVersion.EXE) == null) {
            System.err.println("install needs the whatsappfx program itself, not a jar run.");
            return 1;
        }
        var home = Path.of(System.getProperty("user.home"));
        var script = home.resolve(".local/bin/whatsappfx");
        var aside = script.resolveSibling("whatsappfx.old");
        try {
            if (!stopRunning()) {
                System.err.println("WhatsappFx is still running. Quit it (its menu bar icon, Quit), then run this again.");
                return 1;
            }
            var old = oldScript(script, "whatsappfx");
            if (old) Files.move(script, aside, StandardCopyOption.REPLACE_EXISTING); // jr makes no link over a file
            var done = Install.app("whatsappfx").displayName("WhatsappFx").menuShortcut(false).run();
            if (done.command() == null || !Files.isSymbolicLink(done.command())) {
                if (old) Files.move(aside, script, StandardCopyOption.REPLACE_EXISTING);
                System.err.println("Not installed.");
                return 1;
            }
            var binary = done.command().toRealPath();
            if (Autostart.repointMac(binary)) System.out.println("Start at logon now starts " + binary);
            if (old) {
                Files.deleteIfExists(aside);
                removeOldJar(home, "whatsappfx.jar");
                System.out.println("Removed the old script and jar. Your messages and settings in ~/chatsgate/whatsappfx are as they were.");
            }
            System.out.println("Open WhatsappFx from Launchpad or ~/Applications, or run:  open -a WhatsappFx");
            return done.ok() ? 0 : 1;
        } catch (IOException e) {
            System.err.println("Not installed: " + e);
            return 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 1;
        }
    }

    /** The jar a running app reads its classes from must not go from under it, so it has to have ended first. */
    private static boolean stopRunning() throws InterruptedException {
        var running = DaemonClient.ifRunning();
        if (running.isEmpty()) return true;
        var process = DaemonClient.readHandshake().flatMap(h -> ProcessHandle.of(h.pid()));
        System.out.println("WhatsappFx is running: asking it to quit. Press F2 in its window to allow that.");
        try {
            DaemonClient.callerCommand = "whatsappfx install";
            running.get().callRaw("quit", Map.of());
        } catch (IOException e) {
            System.err.println(e.getMessage());
            return false;
        }
        if (process.isEmpty()) return true;
        try {
            process.get().onExit().get(90, TimeUnit.SECONDS);
            return true;
        } catch (ExecutionException | TimeoutException e) {
            return false;
        }
    }

    /** True for the launcher script the old install.sh wrote, and nothing else. */
    static boolean oldScript(Path file, String name) throws IOException {
        return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) < 4096
                && new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains(".local/share/whatsappfx/" + name + ".jar");
    }

    static void removeOldJar(Path home, String jar) throws IOException {
        var dir = home.resolve(".local/share/whatsappfx");
        Files.deleteIfExists(dir.resolve(jar));
        if (!Files.isDirectory(dir)) return;
        try (var left = Files.list(dir)) {
            if (left.findAny().isPresent()) return;
        }
        Files.delete(dir);
    }
}
