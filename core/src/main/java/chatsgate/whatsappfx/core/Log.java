package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.wire.Paths2;
import chatsgate.whatsappfx.wire.Problems;
import chatsgate.whatsappfx.wire.Version;

import module java.base;

/** wa.log, kept to a size: when it is full it becomes wa.1.log, that one wa.2.log, and the oldest is dropped. See {@code wire.Problems}. */
public final class Log {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    static final long MAX_BYTES = 5L << 20;
    public static volatile boolean echo = false;

    private Log() {}

    public static void info(String msg) {
        write("INFO ", msg);
    }

    public static void warn(String msg) {
        write("WARN ", msg);
    }

    public static void error(String msg, Throwable t) {
        write("ERROR", msg + (t == null ? "" : " :: " + chain(t) + where(t)));
    }

    /** Once per run of the app: which build wrote the lines that follow, and from here on an error no thread caught is written down too. */
    public static void started() {
        var rt = Runtime.getRuntime();
        info("started WhatsappFx " + Version.current() + ", " + System.getProperty("os.name") + " " + System.getProperty("os.arch")
                + ", Java " + Runtime.version() + ", heap up to " + rt.maxMemory() / 1_048_576 + " MB, " + rt.availableProcessors() + " processors");
        Thread.setDefaultUncaughtExceptionHandler((thread, t) -> error("uncaught in thread " + thread.getName(), t));
    }

    /** Where the deepest cause was thrown, and the first line of ours on the way there. */
    static String where(Throwable t) {
        var depth = 0;
        while (t.getCause() != null && t.getCause() != t && depth++ < 6) t = t.getCause();
        var stack = t.getStackTrace();
        if (stack.length == 0) return "";
        var ours = Arrays.stream(stack).filter(f -> f.getClassName().startsWith("chatsgate.")).findFirst();
        return " at " + frame(stack[0]) + ours.filter(f -> f != stack[0]).map(f -> " from " + frame(f)).orElse("");
    }

    private static String frame(StackTraceElement f) {
        return f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName() + ":" + f.getLineNumber();
    }

    /** The exception and what caused it, so a wrapper ("Error in execution in lock") names the real cause; with the heap when memory ran out. */
    public static String chain(Throwable t) {
        var out = String.valueOf(t);
        var memory = t instanceof VirtualMachineError;
        var depth = 0;
        for (var c = t.getCause(); c != null && c != t && depth++ < 6; c = c.getCause()) {
            out += " <- " + c;
            memory |= c instanceof VirtualMachineError;
        }
        if (!memory) return out;
        var rt = Runtime.getRuntime();
        return out + " (heap " + (rt.totalMemory() - rt.freeMemory()) / 1_048_576 + " of " + rt.maxMemory() / 1_048_576 + " MB used)";
    }

    private static synchronized void write(String level, String msg) {
        var line = STAMP.format(LocalDateTime.now()) + " " + level + " " + msg;
        if (echo) System.err.println(line);
        try {
            var f = Paths2.logFile();
            Files.createDirectories(f.getParent());
            rotate(f, MAX_BYTES);
            Files.write(f, (line + "\n").getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    static void rotate(Path f, long max) {
        try {
            if (!Files.exists(f) || Files.size(f) < max) return;
            for (var i = Problems.OLDER; i > 0; i--) {
                var from = i == 1 ? f : Problems.older(f, i - 1);
                if (Files.exists(from)) Files.move(from, Problems.older(f, i), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
            // somebody has it open: the next line tries again
        }
    }

}
