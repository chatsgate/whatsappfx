package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.wire.DaemonClient;

import java.util.Map;

/**
 * A main class that is not the Application subclass.
 *
 * <p>Launching an Application directly from a shaded jar fails with "JavaFX runtime components are
 * missing": the launcher checks whether the main class extends Application and then insists on the
 * module path. One level of indirection sidesteps the check.
 */
public final class Launcher {

    public static void main(String[] args) {
        littlejlib.vertbar.VertBar.prepare(); // before JavaFX starts, however the app is launched: the chats window is an EXTENDED stage
        // An agent asking a GUI what it does should not be answered by a window opening on somebody's
        // screen, so --help prints and exits instead of launching.
        for (var a : args) {
            if (a.equals("--help") || a.equals("-h") || a.equals("/?")) {
                help();
                return;
            }
            if (a.equals("--version") || a.equals("-V")) {
                System.out.println("WhatsappFx " + chatsgate.whatsappfx.wire.Version.current());
                return;
            }
        }
        // the program's own commands: before anything that would show or start the app
        // a server may send this much ahead of what was read, for every download: Java's own 16 MB each filled the memory while the disk was slow (PRP 002R)
        System.setProperty("jdk.httpclient.windowsize", "2097152");
        System.setProperty("jdk.httpclient.connectionWindowSize", "2097152");
        if (args.length == 1 && args[0].equals("install")) System.exit(SelfInstall.run());
        if (args.length == 1 && args[0].equals("uninstall")) System.exit(SelfInstall.uninstall());
        if (args.length == 1 && args[0].equals("update")) {
            System.out.println(SelfUpdate.update(AppVersion.now()));
            return;
        }
        if (args.length == 2 && args[0].equals("give-back")) System.exit(giveBack(java.nio.file.Path.of(args[1])));
        if (showRunning(args)) return;
        // the menu bar and the Dock name the app after this; without it a jar run says "java"
        if (chatsgate.whatsappfx.wire.Os.MAC) System.setProperty("apple.awt.application.name", "WhatsappFx");
        App.main(args);
    }

    /**
     * One whatsappfx at a time: a second launch asks the running one to show its chats and ends. Without this the second
     * one would find the index locked and die after the window had flashed up.
     */
    static boolean showRunning(String[] args) {
        try {
            var running = DaemonClient.ifRunning();
            if (running.isEmpty()) return false;
            if (!java.util.List.of(args).contains("--background")) running.get().callRaw("show", Map.of());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Before going back to 0.3.16 or earlier: see core.GiveBack. */
    private static int giveBack(java.nio.file.Path bridge) {
        try {
            if (DaemonClient.ifRunning().isPresent()) {
                System.out.println("WhatsappFx is running: quit it first (whatsappcli quit).");
                return 1;
            }
        } catch (Exception notRunning) {
            // what does not answer is not running
        }
        var failed = new java.util.concurrent.atomic.AtomicBoolean();
        chatsgate.whatsappfx.core.GiveBack.run(bridge, failed).forEach(System.out::println);
        return failed.get() ? 1 : 0;
    }

    private static void help() {
        // Explicitly UTF-8, not System.out: under PowerShell the default console encoding turned every
        // dash in this text into a replacement character.
        var out = new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),
                true, java.nio.charset.StandardCharsets.UTF_8);
        out.println("""
                WhatsappFx — WhatsApp on this PC. Its window is the chats; it lives in the system tray and keeps
                receiving when the window is closed. It holds the ArcadeDB index, the WhatsApp session and the
                write gate, and serves whatsappcli, which needs it running.

                  whatsappfx                start it and open the chats (if running: just open the chats)
                  whatsappfx --background   start it in the tray only (how start-at-logon runs it)
                  whatsappfx --wallet-open[=hours]   start with command-line approvals open (default and maximum 4 h; for test runs)
                  whatsappfx --cli-open[=hours]      local development builds only: the same, default 4, maximum 12 h
                  whatsappfx install                 install this program and its whatsappcli for you (no administrator)
                  whatsappfx update                  fetch the newest release, for whatsappfx and whatsappcli
                  whatsappfx give-back <session-bridge>   before going back to 0.3.16 or earlier: gives it the logins (see the README)
                  whatsappfx uninstall               Mac: remove the app and its commands (your data is kept)
                  whatsappcli status                 check it is up and linked
                  whatsappcli quit                   stop it cleanly, from anywhere

                Chats window: F1 settings, F2 search, F3 write, F5 refresh, F8 older messages,
                F11 maximize, Esc back / close. Enter opens a chat, then sends; Shift+Enter new line.
                Shift+F3 records a voice message (or the microphone in the write box): Enter sends it, Esc deletes it.

                Settings window (F1, or the tray menu): this PC's link, approved programs, attachments, and
                  F3 link by code (type the number first)   F4 link by QR
                  F5 programs approved to use whatsappcli    F6 revoke all approvals
                  F7 start at logon on/off                  F8 copy the state
                  F10 unlink this PC (press it twice)
                  General: F6 dark or light theme (also in the tray menu). About: F5 check for updates.

                Tray: left click opens the chats (with several numbers it asks which one, or all); right click opens the menu
                (a number's chats and settings, dark or light, approved programs, sound, test notification, check for updates, quit). A notice for a new
                message or call opens that chat when clicked.

                Several numbers: each has its own window, name and colour (settings, "This number": F2 name, F3 colour,
                F4 add another number). whatsappcli --account <name> picks one; 'whatsappcli accounts' lists them.

                Linking: phone, WhatsApp, Linked devices, Link a device (or "Link with phone number
                instead" for F3). A linked device left offline about a fortnight is unlinked by WhatsApp
                and must be linked again, which costs another full history sync, so leave start at logon on.

                Everything else is done through whatsappcli. Run 'whatsappcli --help'.

                Data lives in ~\\chatsgate\\whatsappfx (config, journals, index, log, connector);
                attachments go to the folder set in the settings window (default: media under that folder).

                After stopping it, wait ~15s before starting it again: closing the index can take
                that long, and a second instance cannot open it while the first still holds the lock.
                """);
    }
}
