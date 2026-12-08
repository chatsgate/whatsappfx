package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Autostart;
import chatsgate.whatsappfx.wire.DaemonClient;
import chatsgate.whatsappfx.wire.Os;
import jarrunner.jr.apputils.Install;

import module java.base;

/**
 * {@code whatsappfx install}: the one downloaded program installs itself (jr-apputils: on Windows into
 * %LOCALAPPDATA%\Programs\whatsappfx with PATH and Start Menu; on a Mac WhatsappFx.app in ~/Applications and the command in
 * ~/.local/bin), puts the whatsappcli of its own release beside it, and points an existing start-at-logon entry at itself. On a
 * Mac it also takes away what the earlier preview left (launcher scripts, and jars in ~/.local/share/whatsappfx). The data
 * folder ~/chatsgate/whatsappfx is not touched.
 */
final class SelfInstall {

    private SelfInstall() {}

    static int run() {
        if (AppVersion.prop(AppVersion.EXE) == null) {
            System.err.println("install needs the whatsappfx program itself, not a jar run.");
            return 1;
        }
        var home = Path.of(System.getProperty("user.home"));
        var script = home.resolve(".local/bin/whatsappfx");
        var aside = script.resolveSibling("whatsappfx.old");
        try {
            var old = Os.MAC && oldScript(script, "whatsappfx");
            if (old && !stopRunning()) {
                System.err.println("WhatsappFx is still running. Quit it (its menu bar icon, Quit), then run this again.");
                return 1;
            }
            if (old) Files.move(script, aside, StandardCopyOption.REPLACE_EXISTING); // jr makes no link over a file
            var done = Install.app("whatsappfx").displayName("WhatsappFx").description("WhatsappFx").run();
            if (done.command() == null || Os.MAC && !Files.isSymbolicLink(done.command())) {
                if (old) Files.move(aside, script, StandardCopyOption.REPLACE_EXISTING);
                System.err.println("Not installed.");
                return 1;
            }
            var program = done.command().toRealPath();
            if (Autostart.repoint(program)) System.out.println("Start at logon now starts " + program);
            if (old) {
                Files.deleteIfExists(aside);
                removeOldJar(home, "whatsappfx.jar");
            }
            var cli = installCli(Os.MAC ? done.command() : program);
            if (cli && Os.MAC) removeOldJar(home, "whatsappcli.jar");
            System.out.println(Os.MAC ? "Open WhatsappFx from Launchpad or ~/Applications, or run:  open -a WhatsappFx"
                    : "Start WhatsappFx from the Start Menu.");
            return done.ok() && cli ? 0 : 1;
        } catch (IOException e) {
            System.err.println("Not installed: " + e);
            return 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 1;
        }
    }

    /** {@code whatsappfx uninstall}, Mac only: the app, both commands and start at logon go; the data folder stays. */
    static int uninstall() {
        if (!Os.MAC) {
            System.err.println("uninstall is built for the Mac only.");
            return 1;
        }
        try {
            if (!stopRunning()) {
                System.err.println("WhatsappFx is still running. Quit it (its menu bar icon, Quit), then run this again.");
                return 1;
            }
            Autostart.disable();
            var done = Install.uninstall("whatsappfx");
            if (!done.ok()) return 1;
            Files.deleteIfExists(Path.of(System.getProperty("user.home"), ".local/bin/whatsappcli"));
            System.out.println("Your messages, link and settings in ~/chatsgate/whatsappfx were kept.");
            return 0;
        } catch (IOException e) {
            System.err.println("Not uninstalled: " + e);
            return 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 1;
        }
    }

    /** The whatsappcli of this release, checked against the release's SHA256SUMS, beside the installed command. */
    private static boolean installCli(Path command) throws IOException, InterruptedException {
        var jar = AppVersion.prop(AppVersion.JAR_URL);
        if (jar == null) {
            System.out.println("A development build: whatsappcli is not fetched.");
            return true;
        }
        var release = jar.substring(0, jar.lastIndexOf('/') + 1);
        var asset = Os.MAC ? "whatsappcli-macos-arm64" : "whatsappcli.exe";
        var target = command.resolveSibling(Os.MAC ? "whatsappcli" : "whatsappcli.exe");
        var part = target.resolveSibling(target.getFileName() + ".new");
        var sums = target.resolveSibling("whatsappcli.sums");
        try {
            if (!fetch(release + "SHA256SUMS", sums) || !fetch(release + asset, part) || !sha256(part).equals(sumOf(Files.readString(sums), asset))) {
                System.err.println("whatsappcli was not installed (download or checksum failed): run 'whatsappfx install' again.");
                return false;
            }
            part.toFile().setExecutable(true, false);
            try {
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (FileSystemException busy) { // Windows lets a running exe be renamed, not overwritten
                Files.move(target, target.resolveSibling(target.getFileName() + ".jr-replaced"), StandardCopyOption.REPLACE_EXISTING);
                Files.move(part, target);
            }
            System.out.println("Installed " + target);
            return true;
        } finally {
            Files.deleteIfExists(part);
            Files.deleteIfExists(sums);
        }
    }

    /** curl ships with Windows 10 and later and with macOS, and is what jr itself downloads with on a Mac. */
    private static boolean fetch(String url, Path to) throws IOException, InterruptedException {
        return new ProcessBuilder("curl", "-fsSL", "--retry", "3", "-o", to.toString(), url).inheritIO().start().waitFor() == 0;
    }

    static String sumOf(String sums, String asset) {
        return sums.lines().map(l -> l.strip().split("\\s+")).filter(p -> p.length == 2 && p[1].equals(asset)).map(p -> p[0]).findFirst().orElse(null);
    }

    private static String sha256(Path file) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The jar a running app reads its classes from must not go from under it, so it has to have ended first. */
    private static boolean stopRunning() throws InterruptedException {
        var running = DaemonClient.ifRunning();
        if (running.isEmpty()) return true;
        var process = DaemonClient.readHandshake().flatMap(h -> ProcessHandle.of(h.pid()));
        System.out.println("WhatsappFx is running: asking it to quit. Press F2 in its window to allow that.");
        try {
            DaemonClient.callerCommand = "whatsappfx install or uninstall";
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

    /** True for the launcher script of the earlier Mac preview, and nothing else. */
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
