package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Log;

import module java.base;

import static java.lang.foreign.ValueLayout.*;

/**
 * The version a Windows exe carries as its ProductVersion string (jr-maven-plugin stamps the release's whole version there, such
 * as 0.3.0-beta.1), read through version.dll without running the exe. Kept per file until its size or time changes, because
 * Settings asks every two seconds. Null when it cannot be read, and off Windows.
 */
final class ExeVersion {

    static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");
    private static final Map<Path, Seen> SEEN = new ConcurrentHashMap<>();

    /** What one file said, with the size and time it had then. */
    private record Seen(long size, long modified, String version) {}

    private ExeVersion() {}

    static String of(Path exe) {
        if (!WINDOWS || exe == null) return null;
        try {
            var size = Files.size(exe);
            var modified = Files.getLastModifiedTime(exe).toMillis();
            var seen = SEEN.get(exe);
            if (seen != null && seen.size() == size && seen.modified() == modified) return seen.version();
            var v = read(exe);
            SEEN.put(exe, new Seen(size, modified, v));
            return v;
        } catch (IOException e) {
            return null;
        }
    }

    private static String read(Path exe) {
        try (var arena = Arena.ofConfined()) {
            var linker = Linker.nativeLinker();
            var dll = SymbolLookup.libraryLookup("version", arena);
            var sizeOf = linker.downcallHandle(dll.findOrThrow("GetFileVersionInfoSizeW"), FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));
            var infoOf = linker.downcallHandle(dll.findOrThrow("GetFileVersionInfoW"), FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS));
            var query = linker.downcallHandle(dll.findOrThrow("VerQueryValueW"), FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS));
            var name = arena.allocateFrom(exe.toAbsolutePath().toString(), StandardCharsets.UTF_16LE);
            var n = (int) sizeOf.invoke(name, MemorySegment.NULL);
            if (n <= 0) return null;
            var info = arena.allocate(n);
            if ((int) infoOf.invoke(name, 0, n, info) == 0) return null;
            var at = arena.allocate(ADDRESS);
            var len = arena.allocate(JAVA_INT);
            var lang = "040904b0";
            if ((int) query.invoke(info, arena.allocateFrom("\\VarFileInfo\\Translation", StandardCharsets.UTF_16LE), at, len) != 0 && len.get(JAVA_INT, 0) >= 4) {
                var t = at.get(ADDRESS, 0).reinterpret(4);
                lang = String.format("%04x%04x", t.get(JAVA_SHORT_UNALIGNED, 0), t.get(JAVA_SHORT_UNALIGNED, 2));
            }
            if ((int) query.invoke(info, arena.allocateFrom("\\StringFileInfo\\" + lang + "\\ProductVersion", StandardCharsets.UTF_16LE), at, len) == 0) return null;
            var chars = len.get(JAVA_INT, 0);
            if (chars <= 0) return null;
            var v = new String(at.get(ADDRESS, 0).reinterpret(chars * 2L).toArray(JAVA_CHAR_UNALIGNED)).replace("\0", "").strip();
            return v.isEmpty() ? null : v;
        } catch (Throwable t) {
            Log.warn("version of " + exe.getFileName() + " not read: " + t);
            return null;
        }
    }
}
