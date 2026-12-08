package chatsgate.whatsappfx.cli;

import chatsgate.whatsappfx.wire.Os;

import module java.base;

/**
 * {@code whatsappcli install} and {@code update}: the two commands that need no running app. On a Mac install copies the binary
 * to ~/.local/bin/whatsappcli (replacing the old install.sh's script and jar); update is jr's own, which replaces the binary.
 */
final class SelfCommands {

    private static final String PATH_LINE = "export PATH=\"$HOME/.local/bin:$PATH\"  # added by whatsappcli";

    private SelfCommands() {}

    /** The program jr started this from, or null for a jar run. */
    private static Path program() {
        var exe = System.getProperty("io.github.jarrunner.jr.exe");
        return exe == null || exe.isBlank() ? null : Path.of(exe);
    }

    static int install() throws IOException {
        var program = program();
        if (!Os.MAC || program == null) {
            System.err.println(Os.MAC ? "install needs the whatsappcli program itself, not a jar run."
                    : "install is for the Mac. On Windows keep whatsappfx.exe and whatsappcli.exe in one folder on your PATH.");
            return 1;
        }
        var home = Path.of(System.getProperty("user.home"));
        var bin = home.resolve(".local/bin");
        var target = bin.resolve("whatsappcli");
        Files.createDirectories(bin);
        if (!Files.exists(target) || !Files.isSameFile(program, target)) {
            var part = bin.resolve("whatsappcli.new");
            Files.copy(program, part, StandardCopyOption.REPLACE_EXISTING);
            part.toFile().setExecutable(true, false);
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        System.out.println("Installed " + target);
        removeOldJar(home.resolve(".local/share/whatsappfx"));
        addToPath(home.resolve(".zprofile"), bin);
        return 0;
    }

    private static void removeOldJar(Path dir) throws IOException {
        if (!Files.deleteIfExists(dir.resolve("whatsappcli.jar"))) return;
        try (var left = Files.list(dir)) {
            if (left.findAny().isPresent()) return;
        }
        Files.delete(dir);
    }

    private static void addToPath(Path profile, Path bin) throws IOException {
        var path = Objects.requireNonNullElse(System.getenv("PATH"), "");
        if (Arrays.asList(path.split(":")).contains(bin.toString())) return;
        var have = Files.exists(profile) ? Files.readString(profile) : "";
        if (have.contains(".local/bin")) return;
        Files.writeString(profile, have + (have.isEmpty() || have.endsWith("\n") ? "" : "\n") + PATH_LINE + "\n");
        System.out.println("Added ~/.local/bin to PATH in " + profile + " (new terminals see it)");
    }

    static int update() throws IOException, InterruptedException {
        var program = program();
        if (program == null) {
            System.err.println("update needs the whatsappcli program itself, not a jar run.");
            return 1;
        }
        return new ProcessBuilder(program.toString(), "-Xjr:update").inheritIO().start().waitFor();
    }
}
