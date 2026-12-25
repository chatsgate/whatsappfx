package chatsgate.whatsappfx.cli;

import module java.base;

import static java.lang.foreign.ValueLayout.*;

/**
 * The arguments as they were typed. On Windows the JVM is handed them in the system's old code page: a letter outside it (Hindi,
 * Arabic, an emoji) comes as "?", and a word with "?" is then even taken for a file pattern. Windows itself still has the line whole.
 */
final class WindowsArgs {

    private WindowsArgs() {}

    /** {@code given}, or what Windows has when that holds letters beyond ASCII and this program was started by its own exe. */
    static String[] of(String[] given) {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return given;
        try {
            var all = split();
            if (all.isEmpty() || all.getFirst().toLowerCase(Locale.ROOT).matches(".*\\bjavaw?(\\.exe)?")) return given;
            var typed = all.stream().skip(1).filter(a -> !a.startsWith("-Xjr:")).toList();
            return typed.stream().allMatch(a -> a.chars().allMatch(c -> c < 128)) ? given : typed.toArray(String[]::new);
        } catch (Throwable e) {
            return given;
        }
    }

    static List<String> split() throws Throwable {
        var linker = Linker.nativeLinker();
        try (var arena = Arena.ofConfined()) {
            var kernel = SymbolLookup.libraryLookup("kernel32", arena);
            var shell = SymbolLookup.libraryLookup("shell32", arena);
            var line = (MemorySegment) linker.downcallHandle(kernel.find("GetCommandLineW").orElseThrow(), FunctionDescriptor.of(ADDRESS)).invokeExact();
            var n = arena.allocate(JAVA_INT);
            var argv = (MemorySegment) linker.downcallHandle(shell.find("CommandLineToArgvW").orElseThrow(), FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS)).invokeExact(line, n);
            if (argv.address() == 0) return List.of();
            try {
                var count = n.get(JAVA_INT, 0);
                var each = argv.reinterpret(count * ADDRESS.byteSize());
                return IntStream.range(0, count).mapToObj(i -> each.getAtIndex(ADDRESS, i).reinterpret(Long.MAX_VALUE).getString(0, StandardCharsets.UTF_16LE)).toList();
            } finally {
                var ignored = (MemorySegment) linker.downcallHandle(kernel.find("LocalFree").orElseThrow(), FunctionDescriptor.of(ADDRESS, ADDRESS)).invokeExact(argv);
            }
        }
    }
}
