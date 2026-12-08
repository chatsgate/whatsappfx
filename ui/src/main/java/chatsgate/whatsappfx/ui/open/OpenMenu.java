package chatsgate.whatsappfx.ui.open;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.wire.Os;
import javafx.scene.control.MenuItem;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import module java.base;

/** The menu rows for one file: open it, choose the program for its kind, go back to the system's, show it in its folder. */
public final class OpenMenu {

    private OpenMenu() {}

    /** {@code withOpen}: the first row opens it (left out where the caller has its own "Open"). */
    public static List<MenuItem> items(Config config, Window owner, Path file, Consumer<String> say, boolean withOpen) {
        var ext = Opener.extension(file);
        var kind = ext.isEmpty() ? "these" : "." + ext;
        var chosen = config.openWith(ext);
        var out = new ArrayList<MenuItem>();
        if (withOpen) out.add(item(chosen == null ? "Open" : "Open in " + name(chosen), () -> Opener.open(config, file, say)));
        out.add(item("Choose the app for " + kind + " files…", () -> choose(config, owner, file, say)));
        if (Opener.WINDOWS) out.add(item("Windows 'Open with' window…", () -> Opener.systemChooser(file, say)));
        if (chosen != null) out.add(item("Use the system's app again (not " + name(chosen) + ")", () -> config.openWith(ext, null)));
        out.add(item("Show in folder", () -> Opener.reveal(file, say)));
        return out;
    }

    /** Asks for a program, remembers it for this kind of file and opens the file in it. FX thread. */
    static void choose(Config config, Window owner, Path file, Consumer<String> say) {
        var chooser = new FileChooser();
        chooser.setTitle("Open ." + Opener.extension(file) + " files with");
        var start = Os.MAC ? new File("/Applications") : Opener.WINDOWS ? new File(String.valueOf(System.getenv("ProgramFiles"))) : new File("/usr/bin");
        if (start.isDirectory()) chooser.setInitialDirectory(start);
        if (Os.MAC) chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Applications", "*.app"));
        else if (Opener.WINDOWS) chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Programs", "*.exe"));
        var picked = chooser.showOpenDialog(owner);
        if (picked == null) return;
        config.openWith(Opener.extension(file), picked.getAbsolutePath());
        Opener.open(config, file, say);
    }

    static String name(String program) {
        return String.valueOf(Path.of(program).getFileName()).replaceFirst("(?i)[.](app|exe)$", "");
    }

    private static MenuItem item(String text, Runnable action) {
        var i = new MenuItem(text);
        i.setMnemonicParsing(false);
        i.setOnAction(e -> action.run());
        return i;
    }
}
