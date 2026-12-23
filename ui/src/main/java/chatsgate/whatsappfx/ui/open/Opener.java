package chatsgate.whatsappfx.ui.open;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Os;

import module java.base;

/**
 * Opening a file of a chat or a call (PRP 001S): in the program chosen for its kind (by extension, kept in the settings), else the
 * system's, and then only when the kind is safe to open ({@link SafeKinds}). {@code say} gets what went wrong, on any thread.
 */
public final class Opener {

    static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    private Opener() {}

    public static String extension(Path file) {
        var name = String.valueOf(file.getFileName());
        var dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** The command that opens {@code file} in {@code program}; on a Mac an application bundle goes through {@code open -a}. */
    static List<String> command(boolean mac, String program, Path file) {
        var f = file.toAbsolutePath().toString();
        return mac && program.endsWith(".app") ? List.of("open", "-a", program, f) : List.of(program, f);
    }

    public static void open(Config config, Path file, Consumer<String> say) {
        var program = config == null ? (String) null : config.openWith(extension(file));
        if (program == null && !SafeKinds.opens(file)) {
            say.accept("Not opened: this kind of file can run on your computer. It is shown in its folder; open it there if you trust it.");
            reveal(file, say);
            return;
        }
        run("open", say, () -> {
            if (!Files.exists(file)) throw new FileNotFoundException("the file is no longer there");
            if (program == null) java.awt.Desktop.getDesktop().open(file.toFile());
            else if (!Files.exists(Path.of(program))) throw new FileNotFoundException("the chosen program is gone; choose another under 'Open with'");
            else new ProcessBuilder(command(Os.MAC, program, file)).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        });
    }

    /** Windows' own "Open with" window, which also lists the programs of the Store. */
    static void systemChooser(Path file, Consumer<String> say) {
        run("open", say, () -> new ProcessBuilder("rundll32.exe", "shell32.dll,OpenAs_RunDLL", file.toAbsolutePath().toString()).start());
    }

    public static void reveal(Path file, Consumer<String> say) {
        run("show", say, () -> {
            if (WINDOWS) new ProcessBuilder("explorer.exe", "/select," + file.toAbsolutePath()).start();
            else if (Os.MAC) new ProcessBuilder("open", "-R", file.toAbsolutePath().toString()).start();
            else java.awt.Desktop.getDesktop().open(file.toAbsolutePath().getParent().toFile());
        });
    }

    private static void run(String what, Consumer<String> say, Task task) {
        Thread.ofVirtual().name(what + "-file").start(() -> {
            try {
                task.run();
            } catch (Exception e) {
                Log.warn("could not " + what + " the file: " + e.getMessage());
                say.accept("could not " + what + " it: " + e.getMessage());
            }
        });
    }
}
