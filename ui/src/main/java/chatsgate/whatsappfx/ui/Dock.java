package chatsgate.whatsappfx.ui;

import javafx.application.Platform;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Os;

import java.awt.Desktop;
import java.awt.Taskbar;

/**
 * What a Mac needs beyond the tray: the Dock icon shows our mark rather than Java's cup, a click on the Dock icon when no window is
 * open asks which number to open, and Cmd+Q (through Glass, see {@link #glass()}) stops the app the way the tray's Quit does (asking first when a call is on). The Dock icon
 * is also the way back when the menu-bar icon is hidden (a notch, or too many menu-bar items) or no tray is available. Every call is
 * best-effort: nothing here may stop the app from starting. Not a Mac: does nothing.
 *
 * <p>Two events can mean "a person clicked the Dock icon": the reopen event, and the app coming to the front. JavaFX owns the Mac
 * application delegate, so whether AWT's reopen reaches us is not certain; the second is the net under it. Both write one line to
 * wa.log, so a click that did nothing can be told from one that never arrived (PRP 0022).
 */
final class Dock {

    private Dock() {}

    static void install() {
        if (!Os.MAC) return;
        glass();
        try {
            if (Taskbar.isTaskbarSupported() && Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_IMAGE))
                try (var in = Dock.class.getResourceAsStream("whatsappfx-256.png")) { Taskbar.getTaskbar().setIconImage(javax.imageio.ImageIO.read(in)); }
            if (Desktop.isDesktopSupported()) {
                var d = Desktop.getDesktop();
                if (d.isSupported(Desktop.Action.APP_EVENT_REOPENED)) d.addAppEventListener((java.awt.desktop.AppReopenedListener) e -> Platform.runLater(() -> reveal("reopen")));
                else Log.warn("Dock: the reopen event is not supported here");
                if (d.isSupported(Desktop.Action.APP_EVENT_FOREGROUND)) d.addAppEventListener((java.awt.desktop.AppForegroundListener) new java.awt.desktop.AppForegroundListener() {
                    @Override public void appRaisedToForeground(java.awt.desktop.AppForegroundEvent e) { Platform.runLater(() -> reveal("foreground")); }
                    @Override public void appMovedToBackground(java.awt.desktop.AppForegroundEvent e) { }
                });
                if (d.isSupported(Desktop.Action.APP_QUIT_HANDLER)) d.setQuitHandler((e, response) -> {
                    response.cancelQuit(); // the app stops itself, through the same road as the tray's Quit
                    Log.info("Dock: Cmd+Q / Quit asked");
                    Platform.runLater(Tray::quit);
                });
            }
        } catch (Throwable t) {
            Log.warn("Dock integration not set up: " + t);
        }
    }

    /**
     * FX thread. On the Mac runner AWT's events never came (a reopen sent with osascript logged nothing): JavaFX's Glass owns the
     * application delegate. Glass itself is told when the app becomes active, which a Dock click on an app in the background does, so
     * its handler is wrapped: every call goes on to the one JavaFX set, and becoming active also reveals the chats.
     */
    private static void glass() {
        try {
            var app = com.sun.glass.ui.Application.GetApplication();
            var was = app == null ? null : app.getEventHandler();
            if (was == null) {
                Log.warn("Dock: no Glass handler to listen through");
                return;
            }
            app.setEventHandler(new com.sun.glass.ui.Application.EventHandler() {
                @Override public void handleWillFinishLaunchingAction(com.sun.glass.ui.Application a, long t) { was.handleWillFinishLaunchingAction(a, t); }
                @Override public void handleDidFinishLaunchingAction(com.sun.glass.ui.Application a, long t) { was.handleDidFinishLaunchingAction(a, t); }
                @Override public void handleWillBecomeActiveAction(com.sun.glass.ui.Application a, long t) { was.handleWillBecomeActiveAction(a, t); }
                @Override public void handleDidBecomeActiveAction(com.sun.glass.ui.Application a, long t) {
                    was.handleDidBecomeActiveAction(a, t);
                    Platform.runLater(() -> reveal("became active"));
                }
                @Override public void handleWillResignActiveAction(com.sun.glass.ui.Application a, long t) { was.handleWillResignActiveAction(a, t); }
                @Override public void handleDidResignActiveAction(com.sun.glass.ui.Application a, long t) { was.handleDidResignActiveAction(a, t); }
                @Override public void handleDidReceiveMemoryWarning(com.sun.glass.ui.Application a, long t) { was.handleDidReceiveMemoryWarning(a, t); }
                @Override public void handleWillHideAction(com.sun.glass.ui.Application a, long t) { was.handleWillHideAction(a, t); }
                @Override public void handleDidHideAction(com.sun.glass.ui.Application a, long t) { was.handleDidHideAction(a, t); }
                @Override public void handleWillUnhideAction(com.sun.glass.ui.Application a, long t) { was.handleWillUnhideAction(a, t); }
                @Override public void handleDidUnhideAction(com.sun.glass.ui.Application a, long t) { was.handleDidUnhideAction(a, t); }
                @Override public void handleOpenFilesAction(com.sun.glass.ui.Application a, long t, String[] files) { was.handleOpenFilesAction(a, t, files); }
                // Cmd+Q and a quit sent by the system: JavaFX's own handler only closes every window, and AWT's quit handler is never
                // called (Glass owns the delegate), so the app stayed running with no window. It goes the tray's Quit road instead (PRP 002A).
                @Override public void handleQuitAction(com.sun.glass.ui.Application a, long t) {
                    Log.info("Dock: Cmd+Q / Quit asked (Glass)");
                    Platform.runLater(Tray::quit);
                }
                @Override public void handlePreferencesChanged(java.util.Map<String, Object> p) { was.handlePreferencesChanged(p); }
            });
            Log.info("Dock: listening through Glass for the app becoming active");
        } catch (Throwable t) {
            Log.warn("Dock: Glass hook not set up: " + t);
        }
    }

    /** FX thread: the app was clicked on, or came to the front; with no window showing, show the chats (or ask which number). */
    private static void reveal(String why) {
        var showing = Memory.anyShowing();
        Log.info("Dock: " + why + (showing ? ", a window is open" : ", no window open: showing the chats"));
        if (!showing) Tray.chooseCentred();
    }

    /** Any thread: ask the system to put the app in front of the others (a window shown from the background stays behind otherwise). */
    static void front() {
        if (!Os.MAC) return;
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_REQUEST_FOREGROUND))
                Desktop.getDesktop().requestForeground(true);
        } catch (Throwable t) {
            Log.warn("Dock: could not bring the app to the front: " + t);
        }
    }
}
