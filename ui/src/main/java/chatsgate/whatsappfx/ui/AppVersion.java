package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.wire.Os;
import chatsgate.whatsappfx.wire.Version;

import module java.base;

/**
 * Reads which build is running. jr hands the app its exe's config as {@code io.github.jarrunner.jr.*} properties: the version the
 * exe was built as ({@code app.version}, the one {@code -Xjr:update} compares), its update channel, and where its jar comes from.
 * Without them the jar's manifest has the version (the same {@code -Djrexe.version}). A release runs a jar fetched from a release
 * url; an exe whose jar is a file in a build folder, or a run with no exe, is a development build.
 */
public final class AppVersion {

    static final String JR = "io.github.jarrunner.jr.", EXE = JR + "exe", JAR_URL = JR + "jar.sources.0.url", JAR_PATH = JR + "jar.sources.0.path",
            VERSION = JR + "app.version", CHANNEL = JR + "update.channel";

    private AppVersion() {}

    static String prop(String key) {
        var v = System.getProperty(key);
        return v == null || v.isBlank() ? null : v;
    }

    /** Now: the properties, and the versions of the two exes as they are on disk. */
    public static AppBuild now() {
        var exe = prop(EXE);
        var b = new AppBuild().fromExe(exe != null).release(exe != null && prop(JAR_URL) != null)
                .version(Objects.requireNonNullElseGet(prop(VERSION), Version::current))
                .channel(Objects.requireNonNullElse(prop(CHANNEL), "stable")).jarPath(prop(JAR_PATH));
        if (exe == null) return b;
        var app = Path.of(exe);
        var cli = app.resolveSibling(app.getFileName().toString().replace("whatsappfx", "whatsappcli"));
        // on a Mac the app is inside WhatsappFx.app and the command line is in ~/.local/bin ('whatsappfx install' puts it there)
        if (!Files.isRegularFile(cli) && Os.MAC) cli = Path.of(System.getProperty("user.home"), ".local", "bin", "whatsappcli");
        var at = cli;
        return b.exe(app.toString()).exeOnDisk(ExeVersion.of(app)).cli(at.toString()).cliPresent(Files.isRegularFile(at)).cliVersion(ExeVersion.of(at));
    }
}
