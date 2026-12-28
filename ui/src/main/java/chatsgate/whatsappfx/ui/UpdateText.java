package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.wire.Os;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Every sentence "Check for updates" (tray menu, Settings, About) says about versions, built from plain values so a test can give
 * it any case: the build from {@link AppVersion#now()}, jr's answers as {@link JrAnswer}.
 */
final class UpdateText {

    static final String ABOUT = "An opensource alternative to WhatsApp. It is an unofficial client and is not affiliated with WhatsApp.";

    private UpdateText() {}

    /** "0.3.0-beta.1 (beta channel)", or "a development build". */
    static String label(AppBuild b) {
        return b.release() ? b.version() + " (" + b.channel() + " channel)" : "a development build";
    }

    /** The tray menu's item. */
    static String menu(AppBuild b) {
        return "Check for updates  ·  " + (b.release() ? "you have " + b.version() + ", " + b.channel() + " channel" : "development build");
    }

    /** Said at once, while jr is asked. */
    static String checking(AppBuild b) {
        return "You have " + label(b) + ". Checking for updates…";
    }

    /** Said instead of checking, by a build that does not update itself. */
    static String notUpdatable(AppBuild b) {
        if (!b.fromExe()) return "You have a development build, not started from the whatsappfx program (a jar or a test run): there is nothing to update here.";
        return "You have a development build" + (b.jarPath() == null ? "" : " (it runs " + b.jarPath() + ")")
                + ": it does not update itself. Build it again from the source, or install a release.";
    }

    /** What happened, in one line: the app's outcome, then whatsappcli's when it ends on another version or failed. */
    static String result(JrAnswer app, JrAnswer cli) {
        var updated = "updated".equals(app.status());
        var said = updated ? "Updated to " + app.latest() + ": restart WhatsappFx to use it."
                : "current".equals(app.status()) ? oneLine(app.message()) : "Update check failed: " + oneLine(app.message());
        if (cli == null) return said + " whatsappcli is not beside it, so it was not updated.";
        var appNow = updated ? app.latest() : app.version();
        return switch (cli.status()) {
            case "updated" -> said + " whatsappcli: updated to " + cli.latest() + ".";
            case "current" -> Objects.equals(cli.version(), appNow) ? said : said + " whatsappcli: " + oneLine(cli.message());
            default -> said + " whatsappcli: " + oneLine(cli.message());
        };
    }

    static String oneLine(String s) {
        return s == null || s.isBlank() ? "no answer." : s.replaceAll("\\s*\\R\\s*", " ").strip();
    }

    /** About, first row: the app and its version. */
    static String aboutTitle(AppBuild b) {
        return b.release() ? "WhatsappFx " + b.version() : "WhatsappFx, development build";
    }

    /** Under it: the channel, a newer exe that waits for a restart, and what the app is. */
    static String aboutSub(AppBuild b) {
        if (!b.release()) return (b.fromExe() ? "It runs " + b.jarPath() + " and does not update itself." : "Not started from the whatsappfx program.") + " " + ABOUT;
        var waiting = b.exeOnDisk() != null && !b.exeOnDisk().equals(b.version()) ? " " + b.exeOnDisk() + " is installed: restart WhatsappFx to use it." : "";
        return Character.toUpperCase(b.channel().charAt(0)) + b.channel().substring(1) + " channel." + waiting + " " + ABOUT;
    }

    /** About, second row: the command line and its version. */
    static String cliTitle(AppBuild b) {
        var v = b.cliVersion();
        return "Command line: whatsappcli" + (v == null ? "" : !b.release() && v.equals(b.version()) ? ", development build" : " " + v);
    }

    /** Whether whatsappcli is the same build as the app: they are one release and are updated together. */
    static String cliSub(AppBuild b) {
        if (!b.fromExe()) return "whatsappcli.exe sits beside whatsappfx.exe; this run has no exe, so its version is not known.";
        if (Os.MAC) return b.cliPresent() ? "Installed at " + b.cli() + Keys.text(". {F5 updates it|It is updated} with the app.") : "Not installed: run 'whatsappfx install'.";
        if (!b.cliPresent()) return "Not found beside whatsappfx.exe, in " + Path.of(b.exe()).getParent() + ". Install both from the same release.";
        if (b.cliVersion() == null) return "Its version could not be read.";
        if (b.cliVersion().equals(b.version())) return "The same build as the app.";
        if (b.cliVersion().equals(b.exeOnDisk())) return "The same build as the whatsappfx.exe installed beside it, which starts with the next restart (the app still runs " + b.version() + ").";
        return "NOT the same build as the app (" + b.version() + ")" + (b.release() ? Keys.text(": {F5 updates|Check for updates brings} both to the newest release.") : ".");
    }

    /** The line under the command line warns when it is missing or another build. */
    static boolean cliWarn(AppBuild b) {
        if (!b.fromExe()) return false;
        if (!b.cliPresent()) return true;
        var v = b.cliVersion();
        return v != null && !v.equals(b.version()) && !v.equals(b.exeOnDisk());
    }

    /** About, the updates row. */
    static String updatesSub(AppBuild b) {
        return b.release() ? Keys.text("{F5 checks|This checks}") + " for a newer release and installs it, for whatsappfx and whatsappcli (the new version starts next time). The tray menu has it too."
                : "A development build does not update itself: build it again from the source, or install a release.";
    }
}
